package first.robot.sim;

/**
 * A gearbox with slop: the motor rotor turns freely until the gear teeth touch, then pushes the
 * load through slightly springy teeth and chain. This is what makes a high kP chatter. Everything is
 * measured at the output shaft, in radians.
 */
public final class LooseGearbox {
  /** How fast motor and load bounce against each other through the teeth. */
  private static final double TOOTH_FREQUENCY = 2.0 * Math.PI * 50.0;

  private static final double TOOTH_DAMPING_RATIO = 0.15;

  private final double slop;
  private final double rotorInertia;
  private final double stiffness;
  private final double damping;

  private double position;
  private double velocity;

  /**
   * Creates a gearbox with the rotor centered in the slop.
   *
   * @param slop total free play, rad
   * @param rotorInertia rotor inertia reflected to the output, kg m^2
   * @param loadInertia load inertia, kg m^2
   * @param startPosition starting load position, rad
   */
  public LooseGearbox(double slop, double rotorInertia, double loadInertia, double startPosition) {
    this.slop = slop;
    this.rotorInertia = rotorInertia;
    double sharedInertia = rotorInertia * loadInertia / (rotorInertia + loadInertia);
    stiffness = sharedInertia * TOOTH_FREQUENCY * TOOTH_FREQUENCY;
    damping = 2.0 * TOOTH_DAMPING_RATIO * sharedInertia * TOOTH_FREQUENCY;
    position = startPosition;
  }

  /** Returns the torque the teeth put on the load, zero while they aren't touching. */
  public double toothTorque(double loadPosition, double loadVelocity) {
    double gap = position - loadPosition;
    double squeeze = Math.abs(gap) - slop / 2.0;
    if (squeeze <= 0.0) {
      return 0.0;
    }
    double side = Math.signum(gap);
    // Teeth can push but not pull.
    return side
        * Math.max(0.0, stiffness * squeeze + damping * side * (velocity - loadVelocity));
  }

  /**
   * Advances the rotor.
   *
   * @param torque motor torque minus {@link #toothTorque}
   * @param frictionLimit dry friction on the rotor
   * @param dt seconds to advance
   */
  public void step(double torque, double frictionLimit, double dt) {
    double net = MechanismSim.afterFriction(torque, frictionLimit, rotorInertia, velocity, dt);
    velocity += net / rotorInertia * dt;
    position += velocity * dt;
  }

  /** Rotor position at the output, rad. */
  public double position() {
    return position;
  }

  /** Rotor velocity at the output, rad/s. */
  public double velocity() {
    return velocity;
  }
}
