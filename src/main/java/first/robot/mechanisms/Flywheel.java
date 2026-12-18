package first.robot.mechanisms;

import com.ctre.phoenix6.CANBus;
import com.ctre.phoenix6.configs.Slot0Configs;
import com.ctre.phoenix6.configs.TalonFXConfiguration;
import com.ctre.phoenix6.controls.Follower;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.MotorAlignmentValue;
import com.ctre.phoenix6.signals.NeutralModeValue;
import first.robot.sim.MechanismSim;
import first.robot.sim.Nudge;
import java.util.Locale;
import java.util.random.RandomGenerator;
import org.wpilib.command3.Mechanism;
import org.wpilib.epilogue.Logged;
import org.wpilib.math.system.DCMotor;
import org.wpilib.math.system.Models;
import org.wpilib.simulation.FlywheelSim;

/** Shooter flywheel driven by two Kraken X60s. Tuner units are wheel rotations per second. */
@Logged(strategy = Logged.Strategy.OPT_IN)
public class Flywheel implements Mechanism {
  public static final int LEADER_ID = 10;
  public static final int FOLLOWER_ID = 11;

  private static final double WHEEL_RADIUS_METERS = 0.0508;
  private static final double STATOR_LIMIT_AMPS = 60.0;

  /**
   * The parts that change from flywheel to flywheel.
   *
   * @param gearRatio motor rotations per wheel rotation
   * @param inertia wheel inertia, kg m^2
   * @param frictionVolts motor voltage lost to friction
   */
  public record Build(double gearRatio, double inertia, double frictionVolts) {
    public static final Build DEFAULT = new Build(1.0, 0.004, 0.07);

    static Build random(RandomGenerator random) {
      return new Build(
          random.nextInt(2, 7) * 0.25, random.nextDouble(0.002, 0.01), random.nextDouble(0.02, 0.45));
    }
  }

  @Logged final TalonFX leader = new TalonFX(LEADER_ID, new CANBus());
  @Logged final TalonFX follower = new TalonFX(FOLLOWER_ID, new CANBus());

  private final TalonFXConfiguration config = new TalonFXConfiguration();

  public Flywheel() {
    config.MotorOutput.NeutralMode = NeutralModeValue.Coast;
    config.Feedback.SensorToMechanismRatio = Build.DEFAULT.gearRatio();
    config.CurrentLimits.StatorCurrentLimit = STATOR_LIMIT_AMPS;
    config.CurrentLimits.StatorCurrentLimitEnable = true;

    // Tune these in Phoenix Tuner, then copy them here. Restarting the code loads these values.
    config.Slot0.kS = 0.0;
    config.Slot0.kV = 0.0;
    config.Slot0.kP = 0.0;

    applyConfig();
    // The leader is never commanded from code, so Phoenix Tuner has it to itself.
    follower.setControl(new Follower(LEADER_ID, MotorAlignmentValue.Opposed));
  }

  private void applyConfig() {
    MechanismSim.retry(() -> leader.getConfigurator().apply(config));
    MechanismSim.retry(() -> follower.getConfigurator().apply(config));
  }

  /** Creates the simulated flywheel. */
  public MechanismSim createSim() {
    return new MechanismSim(
        "Flywheel", MechanismSim.Kind.VELOCITY, createModel(Build.DEFAULT), leader, follower);
  }

  /** Swaps in a random flywheel with untuned gains, and returns it. */
  public Build randomize(MechanismSim sim, RandomGenerator random) {
    Build build = Build.random(random);
    config.Feedback.SensorToMechanismRatio = build.gearRatio();
    config.Slot0 = new Slot0Configs();
    applyConfig();
    sim.load(createModel(build));
    return build;
  }

  /** Describes what a team would know about a flywheel before tuning it. */
  public static String describe(Build build) {
    return String.format(Locale.ROOT, "%.2f:1, %.4f kg m^2", build.gearRatio(), build.inertia());
  }

  private static MechanismSim.Model createModel(Build build) {
    DCMotor gearbox = DCMotor.getKrakenX60(2);
    double ratio = build.gearRatio();
    var physics =
        new FlywheelSim(
            Models.flywheelFromPhysicalConstants(gearbox, build.inertia(), ratio), gearbox);
    double push =
        MechanismSim.pushToOverpower(STATOR_LIMIT_AMPS, 2, ratio, WHEEL_RADIUS_METERS, 0.0);
    return new MechanismSim.Model(
        physics,
        // FlywheelSim only tracks velocity, so position is integrated here.
        (previous, dt) ->
            new MechanismSim.Shaft(
                previous.position() + physics.getAngularVelocity() * dt,
                physics.getAngularVelocity()),
        ratio,
        build.inertia(),
        WHEEL_RADIUS_METERS,
        new Nudge.Limits(push, 8.0 / ratio, 0.2, 0.3),
        build.frictionVolts(),
        0.0,
        0.005);
  }
}
