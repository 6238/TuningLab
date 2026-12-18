package first.robot.sim;

/**
 * A person pushing on a mechanism. The push ramps up from nothing and lets go when the motor is
 * fighting back with all the current it is allowed, when the mechanism has been moved too far (the
 * loop is too soft to resist), or when the person cannot push any harder.
 */
public final class Nudge {
  /** Why the person let go. */
  public enum Outcome {
    /** The motor reached its stator current limit. */
    MOTOR_AT_LIMIT,
    /** The mechanism gave way before the motor reached its limit: the loop is soft. */
    MOVED_TOO_FAR,
    /** The push set it shaking: the motor drove hard in the direction of the push. */
    STARTED_SHAKING,
    /** It was moving or shaking before the push, so the push says nothing about stiffness. */
    ALREADY_MOVING,
    /** The person ran out of strength first. */
    MAX_FORCE
  }

  /**
   * How hard, how far, and how quickly the disturbance is applied.
   *
   * @param maxForceNewtons strongest push
   * @param maxDisplacement how far they will move it, in the mechanism's units
   * @param rampSeconds time to go from zero to max force
   * @param holdSeconds extra time at max force if nothing else lets go
   */
  public record Limits(
      double maxForceNewtons, double maxDisplacement, double rampSeconds, double holdSeconds) {
    /** A person pushing, ramping over a couple of seconds. */
    public Limits(double maxForceNewtons, double maxDisplacement) {
      this(maxForceNewtons, maxDisplacement, 2.0, 0.3);
    }
  }

  /**
   * A finished push.
   *
   * @param outcome why the person let go
   * @param forceNewtons force at release
   * @param displacement distance moved at release, in the mechanism's units
   * @param amps leader current resisting the push at release
   * @param limitAmps current limit the motor was being pushed toward
   */
  public record Result(
      Outcome outcome, double forceNewtons, double displacement, double amps, double limitAmps) {}

  // The limit must be sustained, so a single spike doesn't count.
  private static final double AT_LIMIT_SECONDS = 0.04;
  // Phoenix's limiter settles a few percent under its setting, so wait for a bit less than that.
  private static final double AT_LIMIT_FRACTION = 0.9;

  private final Limits limits;
  private final double direction;
  private final double start;
  private final double limitAmps;
  private final boolean wasMoving;

  private double elapsed;
  private double atLimitTime;
  private boolean reachedLimit;
  private Result result;

  /**
   * Starts a push.
   *
   * @param limits how hard and how far to push
   * @param direction +1 or -1
   * @param start measurement when the push starts
   * @param limitAmps leader current that counts as the motor being at its limit
   * @param wasMoving whether the mechanism was moving just before the push
   */
  public Nudge(
      Limits limits, double direction, double start, double limitAmps, boolean wasMoving) {
    this.limits = limits;
    this.direction = Math.signum(direction);
    this.start = start;
    this.limitAmps = limitAmps;
    this.wasMoving = wasMoving;
  }

  /**
   * Advances the push.
   *
   * @param measurement current mechanism measurement
   * @param leaderAmps leader torque current, positive toward positive motion
   * @param dt seconds since the last call
   * @return signed force in newtons, zero once the person has let go
   */
  public double update(double measurement, double leaderAmps, double dt) {
    if (result != null) {
      return 0.0;
    }

    elapsed += dt;
    double ramp = Math.max(limits.rampSeconds(), 1e-6);
    double force = limits.maxForceNewtons() * Math.min(1.0, elapsed / ramp);
    double displacement = (measurement - start) * direction;
    double resistingAmps = -leaderAmps * direction;
    boolean atLimit = resistingAmps >= AT_LIMIT_FRACTION * limitAmps;
    reachedLimit |= atLimit;
    // Counts down instead of resetting, so gear bounce can't keep restarting it.
    atLimitTime = Math.max(0.0, atLimitTime + (atLimit ? dt : -dt));

    Outcome outcome = null;
    if (-resistingAmps >= AT_LIMIT_FRACTION * limitAmps) {
      outcome = Outcome.STARTED_SHAKING;
    } else if (atLimitTime >= AT_LIMIT_SECONDS) {
      outcome = Outcome.MOTOR_AT_LIMIT;
    } else if (displacement >= limits.maxDisplacement()) {
      // Sliding after the motor gave everything it had is not a soft loop.
      outcome = reachedLimit ? Outcome.MOTOR_AT_LIMIT : Outcome.MOVED_TOO_FAR;
    } else if (elapsed >= limits.rampSeconds() + limits.holdSeconds()) {
      outcome = Outcome.MAX_FORCE;
    }

    if (outcome != null) {
      if (wasMoving) {
        outcome = Outcome.ALREADY_MOVING;
      }
      result = new Result(outcome, force, displacement, resistingAmps, limitAmps);
      return 0.0;
    }
    return force * direction;
  }

  /** Returns the finished push, or null while the person is still pushing. */
  public Result result() {
    return result;
  }
}
