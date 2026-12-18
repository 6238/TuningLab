// Copyright (c) FIRST and other WPILib contributors.
// Open Source Software; you can modify and/or share it under the terms of
// the WPILib BSD license file in the root directory of this project.

package first.robot;

import org.wpilib.command3.Scheduler;
import org.wpilib.epilogue.Epilogue;
import org.wpilib.epilogue.Logged;
import org.wpilib.epilogue.NotLogged;
import org.wpilib.framework.OpModeRobot;

import first.robot.mechanisms.Arm;
import first.robot.mechanisms.Elevator;
import first.robot.mechanisms.Flywheel;
import first.robot.sim.TuningLabSim;

@Logged
public class Robot extends OpModeRobot {
  public Flywheel flywheel = new Flywheel();
  public Elevator elevator = new Elevator();
  public Arm arm = new Arm();

  @NotLogged private TuningLabSim sim;

  public Robot() {}

  @Override
  public void simulationInit() {
    sim = new TuningLabSim(flywheel, elevator, arm);
    TuningLabSim.selectTuningOpMode();
  }

  @Override
  public void simulationPeriodic() {
    sim.periodic();
  }

  @Override
  public void robotPeriodic() {
    Scheduler.getDefault().run();
    Epilogue.update(this);
  }
}
