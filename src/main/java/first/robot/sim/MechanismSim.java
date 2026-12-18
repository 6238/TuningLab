package first.robot.sim;

import com.ctre.phoenix6.StatusCode;
import com.ctre.phoenix6.StatusSignal;
import com.ctre.phoenix6.configs.CurrentLimitsConfigs;
import com.ctre.phoenix6.configs.FeedbackConfigs;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.AppliedRotorPolarityValue;
import com.ctre.phoenix6.sim.ChassisReference;
import com.ctre.phoenix6.sim.TalonFXSimState;
import com.ctre.phoenix6.sim.TalonFXSimState.MotorType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;
import org.wpilib.math.system.DCMotor;
import org.wpilib.simulation.LinearSystemSim;
import org.wpilib.system.Notifier;
import org.wpilib.system.Timer;

/**
 * Connects simulated Kraken X60s to a WPILib physics sim and lets a person push on it. The Talon FX
 * firmware simulation runs the control loops, so whatever Phoenix Tuner commands is what moves the
 * mechanism.
 */
public final class MechanismSim implements AutoCloseable {
  private static final double PERIOD_SECONDS = 0.002;
  private static final double MAX_STEP_SECONDS = 0.02;
  private static final int CONFIG_ATTEMPTS = 5;
  private static final double BATTERY_VOLTS = 12.0;

  // Moving more than this fraction of the nudge displacement over this long counts as moving.
  private static final double SETTLED_FRACTION = 0.3;
  private static final double SETTLED_SECONDS = 0.5;

  // Motor and gear teeth move much faster than the load, so they get smaller steps.
  private static final double GEARBOX_STEP_SECONDS = 0.00025;

  /** Approximate Kraken X60 rotor inertia, kg m^2. */
  private static final double ROTOR_INERTIA = 2.5e-5;

  // Phoenix's simulated Kraken X60 with FOC, measured from its reported voltage and current.
  private static final double MOTOR_OHMS = 0.02524;
  private static final double MOTOR_VOLTS_PER_RAD_PER_SEC = 0.1246 / (2.0 * Math.PI);

  /** Which quantity the student is controlling, and so what a nudge disturbs. */
  public enum Kind {
    POSITION,
    VELOCITY
  }

  /**
   * The physical mechanism on the other end of the motors.
   *
   * @param physics WPILib sim, built with {@code DCMotor.getKrakenX60}
   * @param reader reads the output shaft out of the sim
   * @param gearRatio motor rotations per output rotation
   * @param loadInertia inertia at the output shaft, kg m^2
   * @param pushRadius distance from the output shaft to where the person pushes, m
   * @param nudge push limits; displacement is in output rotations, or rotations per second
   * @param frictionVolts motor voltage needed to overcome dry friction, which is the ideal kS
   * @param slop free play in the gearbox, in output radians; zero for a rigid connection
   * @param feedbackLag seconds the controlled measurement trails the motor, from filtering and CAN
   */
  public record Model(
      LinearSystemSim<?, ?, ?> physics,
      ShaftReader reader,
      double gearRatio,
      double loadInertia,
      double pushRadius,
      Nudge.Limits nudge,
      double frictionVolts,
      double slop,
      double feedbackLag) {}

  /**
   * Snapshot of the mechanism.
   *
   * @param position output rotations
   * @param velocity output rotations per second
   * @param pushNewtons force the person is applying right now
   * @param nudgeCount number of nudges finished since boot
   * @param lastNudge most recent finished nudge, or null
   */
  public record State(
      double position,
      double velocity,
      double pushNewtons,
      boolean nudging,
      int nudgeCount,
      Nudge.Result lastNudge) {}

  /** Output shaft position and velocity, rad and rad/s. */
  public record Shaft(double position, double velocity) {}

  /** Where the shaft was at a moment in time. */
  private record Sample(double time, Shaft shaft) {}

  private record Motor(TalonFXSimState sim, StatusSignal<AppliedRotorPolarityValue> polarity) {
    /**
     * Torque current, positive toward positive mechanism motion. Phoenix reports simulated current
     * in the direction the motor was told is positive, so inverts and opposed followers have to be
     * undone here.
     */
    double amps() {
      boolean inverted =
          polarity.refresh(false).getValue() == AppliedRotorPolarityValue.PositiveIsClockwise;
      return inverted ? -sim.getTorqueCurrent() : sim.getTorqueCurrent();
    }

    /** Current at a given rotor speed, for steps too short to wait for Phoenix's next update. */
    double ampsAt(double volts, boolean coasting, double rotorSpeed) {
      return coasting ? 0.0 : (volts - rotorSpeed * MOTOR_VOLTS_PER_RAD_PER_SEC) / MOTOR_OHMS;
    }
  }

  /** Reads the shaft out of a WPILib sim after it has advanced by dt. */
  public interface ShaftReader {
    Shaft read(Shaft previous, double dt);
  }

  private final String name;
  private final Kind kind;
  private final DCMotor gearbox;
  private final TalonFX leader;
  private final List<Motor> motors = new ArrayList<>();
  private final Notifier notifier = new Notifier(this::update);
  private final Deque<Sample> delayLine = new ArrayDeque<>();
  private double lastTime;

  // Phoenix needs the raw rotor position to stay continuous when the mechanism is swapped.
  private double rotorOffset;
  private double rotorPosition;

  private Model model;
  private LooseGearbox looseGearbox;
  private double startPosition;
  private Shaft shaft;
  private Shaft delayedShaft;

  // Guarded by this: used by the physics thread and the robot thread.
  private final Deque<Sample> history = new ArrayDeque<>();
  private Nudge nudge;
  private State state;

  /**
   * Creates the simulation.
   *
   * @param name mechanism name
   * @param kind whether the mechanism is position or velocity controlled
   * @param model physical mechanism
   * @param leader leader motor, mounted so counter-clockwise is positive motion
   * @param followers motors mounted facing the leader, so they spin the other way
   */
  public MechanismSim(
      String name, Kind kind, Model model, TalonFX leader, TalonFX... followers) {
    this.name = name;
    this.kind = kind;
    this.leader = leader;
    gearbox = DCMotor.getKrakenX60(1 + followers.length);

    addMotor(leader, ChassisReference.CounterClockwise_Positive);
    for (TalonFX follower : followers) {
      addMotor(follower, ChassisReference.Clockwise_Positive);
    }
    notifier.setName(name + " physics");
    load(model);
  }

  /** Swaps in a different physical mechanism, at rest in its starting position. */
  public synchronized void load(Model model) {
    this.model = model;
    shaft = model.reader().read(new Shaft(0.0, 0.0), 0.0);
    delayedShaft = shaft;
    startPosition = shaft.position();
    rotorOffset = rotorPosition;
    looseGearbox =
        model.slop() > 0.0
            ? new LooseGearbox(
                model.slop(),
                motors.size() * ROTOR_INERTIA * model.gearRatio() * model.gearRatio(),
                model.loadInertia(),
                startPosition)
            : null;
    delayLine.clear();
    history.clear();
    nudge = null;
    int nudgeCount = state == null ? 0 : state.nudgeCount();
    state = new State(toRotations(startPosition), 0.0, 0.0, false, nudgeCount, null);
  }

  /**
   * Returns how hard a person must be able to push to overpower the motors, with some to spare.
   *
   * @param limitAmps stator current limit per motor
   * @param motorCount number of motors
   * @param gearRatio motor rotations per output rotation
   * @param pushRadius distance from the output shaft to the push, m
   * @param gravityNewtons weight felt where the person pushes
   */
  public static double pushToOverpower(
      double limitAmps,
      int motorCount,
      double gearRatio,
      double pushRadius,
      double gravityNewtons) {
    double torque = limitAmps * motorCount * DCMotor.getKrakenX60(1).Kt * gearRatio;
    return 1.3 * torque / pushRadius + gravityNewtons;
  }

  private void addMotor(TalonFX motor, ChassisReference orientation) {
    TalonFXSimState sim = motor.getSimState();
    sim.Orientation = orientation;
    sim.setMotorType(MotorType.KrakenX60);
    sim.setSupplyVoltage(BATTERY_VOLTS);
    var polarity = motor.getAppliedRotorPolarity(false);
    polarity.setUpdateFrequency(100.0);
    motors.add(new Motor(sim, polarity));
  }

  /** Starts running the physics in real time, faster than the robot loop so gains feel right. */
  public void start() {
    lastTime = Timer.getMonotonicTimestamp();
    notifier.startPeriodic(PERIOD_SECONDS);
  }

  /** Retries a config read or write, since one can occasionally time out even in simulation. */
  public static boolean retry(Supplier<StatusCode> operation) {
    for (int attempt = 0; attempt < CONFIG_ATTEMPTS; attempt++) {
      if (operation.get().isOK()) {
        return true;
      }
    }
    return false;
  }

  /** Returns the true gear ratio. */
  public synchronized double gearRatio() {
    return model.gearRatio();
  }

  /**
   * Returns whether the leader is configured with the true gear ratio. Tuner can write back an old
   * ratio if its configs weren't refreshed after the mechanism changed. Blocks on CAN.
   */
  public boolean gearRatioConfigured() {
    var feedback = new FeedbackConfigs();
    return !retry(() -> leader.getConfigurator().refresh(feedback))
        || Math.abs(feedback.SensorToMechanismRatio - gearRatio()) < 0.01;
  }

  /**
   * Starts pushing on the mechanism. Ignored if someone is already pushing. A spinning flywheel is
   * always slowed down, like a game piece being shot through it.
   *
   * @param direction +1 or -1
   */
  public void nudge(double direction) {
    // Use the motor's live limit, since the student can change it in Tuner. This blocks on CAN, so
    // it happens outside the lock to keep the physics running.
    var limits = new CurrentLimitsConfigs();
    boolean limited =
        retry(() -> leader.getConfigurator().refresh(limits)) && limits.StatorCurrentLimitEnable;
    double limitAmps = limited ? limits.StatorCurrentLimit : Double.POSITIVE_INFINITY;

    synchronized (this) {
      if (nudge != null) {
        return;
      }
      Nudge.Limits push = model.nudge();
      double speed = Math.abs(state.velocity());
      if (kind == Kind.VELOCITY && speed > 1.0) {
        direction = -Math.signum(state.velocity());
        // Drag can stop the wheel but not spin it backward.
        push =
            new Nudge.Limits(
                push.maxForceNewtons(),
                Math.min(push.maxDisplacement(), 0.9 * speed),
                push.rampSeconds(),
                push.holdSeconds());
      }
      nudge = new Nudge(push, direction, measurement(), limitAmps, wasMoving());
    }
  }

  private boolean wasMoving() {
    var range =
        history.stream()
            .mapToDouble(sample -> controlled(sample.shaft()))
            .summaryStatistics();
    return range.getMax() - range.getMin() > SETTLED_FRACTION * model.nudge().maxDisplacement();
  }

  /** Lets go early. Does nothing if nobody is pushing. */
  public synchronized void release() {
    nudge = null;
  }

  /** Returns the latest snapshot. */
  public synchronized State state() {
    return state;
  }

  /** Returns the controlled quantity: output rotations, or rotations per second. */
  public synchronized double measurement() {
    return controlled(shaft);
  }

  private double controlled(Shaft shaft) {
    return toRotations(kind == Kind.POSITION ? shaft.position() : shaft.velocity());
  }

  public String name() {
    return name;
  }

  private synchronized void update() {
    double now = Timer.getMonotonicTimestamp();
    double dt = Math.min(now - lastTime, MAX_STEP_SECONDS);
    lastTime = now;
    if (dt <= 0) {
      return;
    }

    double push = updateNudge(motors.get(0).amps(), dt);
    if (looseGearbox == null) {
      stepRigid(push, dt);
    } else {
      stepLoose(push, dt);
    }
    writeFeedback(now);

    history.addLast(new Sample(now, shaft));
    while (history.getFirst().time() < now - SETTLED_SECONDS) {
      history.removeFirst();
    }

    state =
        new State(
            toRotations(shaft.position()),
            toRotations(shaft.velocity()),
            push,
            nudge != null,
            state.nudgeCount(),
            state.lastNudge());
  }

  private double updateNudge(double leaderAmps, double dt) {
    if (nudge == null) {
      return 0.0;
    }
    double push = nudge.update(measurement(), leaderAmps, dt);
    if (nudge.result() != null) {
      state =
          new State(
              state.position(),
              state.velocity(),
              0.0,
              false,
              state.nudgeCount() + 1,
              nudge.result());
      nudge = null;
    }
    return push;
  }

  /** Motors bolted straight to the load. */
  private void stepRigid(double pushNewtons, double dt) {
    // Torque comes from the Talon's current, which already accounts for limits and coast mode.
    double amps = 0.0;
    for (Motor motor : motors) {
      amps += motor.amps();
    }
    double torque = amps * gearbox.Kt * model.gearRatio() + pushNewtons * model.pushRadius();
    stepLoad(
        afterFriction(torque, frictionLimit(), model.loadInertia(), shaft.velocity(), dt), dt);
  }

  /** Motors driving the load through gear slop. */
  private void stepLoose(double pushNewtons, double dt) {
    int count = motors.size();
    double[] volts = new double[count];
    boolean[] coasting = new boolean[count];
    for (int i = 0; i < count; i++) {
      volts[i] = motors.get(i).sim().getMotorVoltage();
      coasting[i] = volts[i] == 0.0 && motors.get(i).amps() == 0.0;
    }

    int steps = (int) Math.ceil(dt / GEARBOX_STEP_SECONDS);
    double stepTime = dt / steps;
    for (int step = 0; step < steps; step++) {
      double rotorSpeed = looseGearbox.velocity() * model.gearRatio();
      double amps = 0.0;
      for (int i = 0; i < count; i++) {
        amps += motors.get(i).ampsAt(volts[i], coasting[i], rotorSpeed);
      }
      double toothTorque = looseGearbox.toothTorque(shaft.position(), shaft.velocity());
      double motorTorque = amps * gearbox.Kt * model.gearRatio();
      looseGearbox.step(motorTorque - toothTorque, frictionLimit(), stepTime);
      stepLoad(toothTorque + pushNewtons * model.pushRadius(), stepTime);
    }
  }

  /** Dry friction felt at the output shaft, N m. */
  private double frictionLimit() {
    return model.frictionVolts() / gearbox.R * gearbox.Kt * model.gearRatio();
  }

  /**
   * Returns the torque left after dry friction. Friction supplies whatever it takes to bring the
   * part to rest, up to its limit, so anything weaker than that stays stuck.
   */
  static double afterFriction(
      double torque, double frictionLimit, double inertia, double velocity, double dt) {
    double torqueToStop = torque + inertia * velocity / dt;
    return torque - Math.clamp(torqueToStop, -frictionLimit, frictionLimit);
  }

  /**
   * Advances the WPILib sim. It only accepts a motor voltage, so the output torque is converted to
   * the voltage that would produce it.
   */
  private void stepLoad(double outputTorque, double dt) {
    double ratio = model.gearRatio();
    model.physics().setInput(gearbox.getVoltage(outputTorque / ratio, shaft.velocity() * ratio));
    model.physics().update(dt);
    shaft = model.reader().read(shaft, dt);
  }

  private void writeFeedback(double now) {
    // The encoder is on the motor, so it sees the rotor and not the load.
    Shaft rotor =
        looseGearbox == null
            ? shaft
            : new Shaft(looseGearbox.position(), looseGearbox.velocity());
    delayLine.addLast(new Sample(now, rotor));
    while (!delayLine.isEmpty() && delayLine.getFirst().time() <= now - model.feedbackLag()) {
      delayedShaft = delayLine.removeFirst().shaft();
    }

    double position = (kind == Kind.POSITION ? delayedShaft : rotor).position() - startPosition;
    double velocity = (kind == Kind.VELOCITY ? delayedShaft : rotor).velocity();
    rotorPosition = rotorOffset + toRotations(position) * model.gearRatio();
    for (Motor motor : motors) {
      motor.sim().setRawRotorPosition(rotorPosition);
      motor.sim().setRotorVelocity(toRotations(velocity) * model.gearRatio());
    }
  }

  private static double toRotations(double radians) {
    return radians / (2.0 * Math.PI);
  }

  @Override
  public void close() {
    notifier.close();
  }
}
