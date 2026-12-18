package first.robot;

import org.wpilib.opmode.OpMode;
import org.wpilib.opmode.Utility;

/**
 * Enables the motors and nothing else. Phoenix Tuner only drives motors while the robot is enabled,
 * and leaving the leaders uncommanded here is what lets Tuner control them.
 */
@Utility(name = Tuning.NAME)
public class Tuning implements OpMode {
  public static final String NAME = "Tuning";
}
