package first.robot.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import first.robot.sim.Nudge.Outcome;
import java.util.function.DoubleUnaryOperator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NudgeTest {
  private static final double DT = 0.002;
  private static final Nudge.Limits LIMITS = new Nudge.Limits(100.0, 1.0);

  /** Pushes until release. Motion and resisting current are functions of force along the push. */
  private static Nudge.Result push(
      double direction, double start, DoubleUnaryOperator motion, DoubleUnaryOperator amps) {
    var nudge = new Nudge(LIMITS, direction, start, 60.0, false);
    double force = 0.0;
    for (int i = 0; i < 5000 && nudge.result() == null; i++) {
      double along = force * direction;
      assertTrue(along >= 0.0 && along <= LIMITS.maxForceNewtons());
      force =
          nudge.update(
              start + direction * motion.applyAsDouble(along),
              -direction * amps.applyAsDouble(along),
              DT);
    }
    assertTrue(nudge.result() != null, "a push must always end");
    assertEquals(0.0, nudge.update(start, 0.0, DT), "no force after letting go");
    return nudge.result();
  }

  @ParameterizedTest
  @ValueSource(doubles = {-1, 1})
  void stiffLoopIsPushedToTheCurrentLimit(double direction) {
    var result = push(direction, 5.0, force -> force * 0.001, force -> force);
    assertEquals(Outcome.MOTOR_AT_LIMIT, result.outcome());
  }

  @ParameterizedTest
  @ValueSource(doubles = {-1, 1})
  void ballShotStillReachesCurrentLimit(double direction) {
    var nudge = new Nudge(new Nudge.Limits(100.0, 1.0, 0.2, 0.3), direction, 5.0, 60.0, false);
    double force = 0.0;
    for (int i = 0; i < 5000 && nudge.result() == null; i++) {
      double along = force * direction;
      force =
          nudge.update(5.0 + direction * along * 0.001, -direction * along, DT);
    }
    assertEquals(Outcome.MOTOR_AT_LIMIT, nudge.result().outcome());
  }

  @ParameterizedTest
  @ValueSource(doubles = {-1, 1})
  void softLoopGivesWay(double direction) {
    var result = push(direction, 5.0, force -> force * 0.1, force -> force);
    assertEquals(Outcome.MOVED_TOO_FAR, result.outcome());
  }

  @ParameterizedTest
  @ValueSource(doubles = {-1, 1})
  void immovableMechanismEndsAtMaxForce(double direction) {
    // Motor current helping the push, such as holding up gravity, is not the motor resisting.
    var result = push(direction, 5.0, force -> 0.0, force -> -30.0);
    assertEquals(Outcome.MAX_FORCE, result.outcome());
  }

  @ParameterizedTest
  @ValueSource(doubles = {-1, 1})
  void unstableLoopIsNeverCalledSoft(double direction) {
    // Current swings to both limits while the mechanism runs away from the push.
    var result =
        push(direction, 5.0, force -> force * 0.1, force -> 60.0 * Math.signum(Math.sin(force * 5)));
    assertEquals(Outcome.STARTED_SHAKING, result.outcome());
  }

  @ParameterizedTest
  @ValueSource(doubles = {-1, 1})
  void briefCurrentDipsDoNotHideTheLimit(double direction) {
    var result =
        push(direction, 5.0, force -> force * 0.001, force -> Math.sin(force * 20) > -0.5 ? 60 : 40);
    assertEquals(Outcome.MOTOR_AT_LIMIT, result.outcome());
    assertTrue(result.forceNewtons() < 20.0, "should let go promptly: " + result);
  }
}
