package first.robot.sim;

import first.robot.Tuning;
import first.robot.mechanisms.Arm;
import first.robot.mechanisms.Elevator;
import first.robot.mechanisms.Flywheel;
import java.util.List;
import java.util.random.RandomGenerator;
import org.wpilib.hardware.hal.OpModeOption;
import org.wpilib.hardware.hal.RobotMode;
import org.wpilib.simulation.DriverStationSim;
import org.wpilib.smartdashboard.Mechanism2d;
import org.wpilib.smartdashboard.MechanismLigament2d;
import org.wpilib.telemetry.Telemetry;
import org.wpilib.util.Color;
import org.wpilib.util.Color8Bit;

/** Everything that only exists in simulation: physics, nudge buttons and the mechanism drawing. */
public final class TuningLabSim {
  private static final Color8Bit NORMAL = new Color8Bit(Color.ORANGE);
  private static final Color8Bit PUSHED = new Color8Bit(Color.RED);
  private static final Color8Bit WHEEL_LINE = new Color8Bit(Color.WHITE);

  private static final double WHEEL_RADIUS = 0.25;
  private static final int WHEEL_WEDGES = 32;

  private final MechanismSim flywheel;
  private final MechanismSim elevator;
  private final MechanismSim arm;
  private final List<NudgeButton> buttons;

  private final Mechanism2d drawing = new Mechanism2d(3.0, 1.6);
  private final MechanismLigament2d wheelHub;
  private final MechanismLigament2d[] wheelFill;
  private final MechanismLigament2d carriage;
  private final MechanismLigament2d armBar;

  public TuningLabSim(Flywheel flywheel, Elevator elevator, Arm arm) {
    this.flywheel = flywheel.createSim();
    this.elevator = elevator.createSim();
    this.arm = arm.createSim();

    double centimeters = Elevator.METERS_PER_ROTATION * 100.0;
    buttons =
        List.of(
            new NudgeButton(this.flywheel, "Shoot ball", -1, "rps", 1.0),
            new NudgeButton(this.elevator, "Push elevator up", 1, "cm", centimeters),
            new NudgeButton(this.elevator, "Push elevator down", -1, "cm", centimeters),
            new NudgeButton(this.arm, "Push arm up", 1, "deg", 360.0),
            new NudgeButton(this.arm, "Push arm down", -1, "deg", 360.0));

    wheelHub =
        drawing
            .getRoot("flywheel", 0.5, 0.6)
            .append(new MechanismLigament2d("hub", 0.0, 0.0, 1.0, NORMAL));
    wheelFill = new MechanismLigament2d[WHEEL_WEDGES];
    double wedgeAngle = 360.0 / WHEEL_WEDGES;
    for (int i = 0; i < WHEEL_WEDGES; i++) {
      wheelFill[i] =
          wheelHub.append(
              new MechanismLigament2d("fill" + i, WHEEL_RADIUS, i * wedgeAngle, 20.0, NORMAL));
    }
    // Diameter line on top of the fill so rotation is visible.
    wheelHub.append(new MechanismLigament2d("spoke", WHEEL_RADIUS, 0.0, 4.0, WHEEL_LINE));
    wheelHub.append(new MechanismLigament2d("spokeBack", WHEEL_RADIUS, 180.0, 4.0, WHEEL_LINE));
    carriage =
        drawing
            .getRoot("elevator", 1.25, 0.2)
            .append(new MechanismLigament2d("carriage", 0.1, 90.0, 10.0, NORMAL));
    armBar =
        drawing
            .getRoot("arm", 2.1, 0.7)
            .append(new MechanismLigament2d("bar", Arm.Build.DEFAULT.lengthMeters(), 0.0, 10.0, NORMAL));

    var random = RandomGenerator.getDefault();
    new RandomizeButton(
        "New flywheel",
        Flywheel.describe(Flywheel.Build.DEFAULT),
        () -> Flywheel.describe(flywheel.randomize(this.flywheel, random)));
    new RandomizeButton(
        "New elevator",
        Elevator.describe(Elevator.Build.DEFAULT),
        () -> Elevator.describe(elevator.randomize(this.elevator, random)));
    new RandomizeButton(
        "New arm",
        Arm.describe(Arm.Build.DEFAULT),
        () -> {
          Arm.Build build = arm.randomize(this.arm, random);
          armBar.setLength(build.lengthMeters());
          return Arm.describe(build);
        });

    this.flywheel.start();
    this.elevator.start();
    this.arm.start();
  }

  /** Selects the Tuning opmode, so the only thing left to do in the Sim GUI is press Enable. */
  public static void selectTuningOpMode() {
    for (OpModeOption option : DriverStationSim.getOpModeOptions()) {
      if (option.name.equals(Tuning.NAME)) {
        DriverStationSim.setDsAttached(true);
        DriverStationSim.setRobotMode(RobotMode.UTILITY);
        DriverStationSim.setOpMode(option.id);
        DriverStationSim.notifyNewData();
      }
    }
  }

  /** Call every robot loop. */
  public void periodic() {
    buttons.forEach(NudgeButton::update);

    var wheel = flywheel.state();
    wheelHub.setAngle(wheel.position() * 360.0);
    Color8Bit wheelColor = wheel.nudging() ? PUSHED : NORMAL;
    for (MechanismLigament2d wedge : wheelFill) {
      wedge.setColor(wheelColor);
    }

    var lift = elevator.state();
    carriage.setLength(0.1 + lift.position() * Elevator.METERS_PER_ROTATION);
    carriage.setColor(lift.nudging() ? PUSHED : NORMAL);

    var pivot = arm.state();
    armBar.setAngle(pivot.position() * 360.0);
    armBar.setColor(pivot.nudging() ? PUSHED : NORMAL);

    Telemetry.log("Mechanisms", drawing);
  }
}
