package org.firstinspires.ftc.teamcode.common.subsystems;

import com.acmerobotics.dashboard.config.Config;

/**
 * Flywheel speeds for each place we shoot from.
 * TeleOp and Auto both use these, so tuning a number here changes it everywhere.
 *
 * THE SPEEDS ARE DASHBOARD-TUNABLE. The enum constant (LINE / WALL / CORNER) is
 * the NAME of the shot; the matching _RPM field below is the SPEED, and that is
 * what you edit live at http://192.168.43.1:8080/dash under "ShotPreset".
 * Launcher re-reads the speed every loop, so dragging WALL_RPM moves a wheel that
 * is already spinning -- you can find the number with the wheel running and the
 * driver watching where the pollen land.
 *
 * Numbers found on the field are still only real once they are typed in here as
 * the new default, because the dashboard forgets everything when the robot
 * restarts. Write them down at the field, commit them at home.
 *
 * To add a new shot: add FAR_ZONE to the list, a FAR_ZONE_RPM field, and a line
 * in rpm(). Keep every preset under about 3500 RPM so the motor can hold speed
 * during a volley.
 */
@Config
public enum ShotPreset {
    LINE,          // A button in TeleOp (tested)
    WALL,          // B button in TeleOp (tested)
    CORNER,        // Y button in TeleOp (ran at the meet as 3600; capped to 3500)
    AUTO_START;    // Auto opening shot. About the old -0.75 power. TUNE ON FIELD.

    public static double LINE_RPM = 2600;
    public static double WALL_RPM = 2800;
    public static double CORNER_RPM = 3500;
    public static double AUTO_START_RPM = 2900;

    /** The speed this shot runs at right now, including any dashboard edit. */
    public double rpm() {
        switch (this) {
            case LINE:   return LINE_RPM;
            case WALL:   return WALL_RPM;
            case CORNER: return CORNER_RPM;
            default:     return AUTO_START_RPM;
        }
    }
}
