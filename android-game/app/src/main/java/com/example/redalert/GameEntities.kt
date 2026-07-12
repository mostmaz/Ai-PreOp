package com.example.redalert

/** Which army a unit belongs to. */
enum class Side { PLAYER, ENEMY }

/**
 * A blueprint for a unit in the army.
 *
 * @param name    short label shown on screen
 * @param cost    credits needed to deploy the unit
 * @param power   attack power points dealt per hit (before the target's armor is subtracted)
 * @param armor   damage reduction: every incoming hit is reduced by this many points
 * @param maxHp   hit points before the unit is destroyed
 * @param speed   march speed in pixels per second
 * @param range   how close (pixels) it must be before it can attack
 * @param cooldown seconds between attacks
 * @param isVehicle infantry (false) vs. vehicle (true) — only affects how it is drawn/sized
 */
data class UnitType(
    val name: String,
    val cost: Int,
    val power: Int,
    val armor: Int,
    val maxHp: Int,
    val speed: Float,
    val range: Float,
    val cooldown: Float,
    val isVehicle: Boolean
)

/**
 * The roster for both armies. These stats are the "power points and armor"
 * that define how the soldiers and vehicles perform in battle.
 *
 *   Unit    Type      Cost  Power  Armor  HP    Notes
 *   ------  --------  ----  -----  -----  ----  ----------------------------
 *   Rifle   Infantry    50      8      2    40  cheap, fast, weak
 *   Rocket  Infantry    80     16      3    35  long range, hits vehicles
 *   L.Tank  Vehicle    150     26     10   120  solid all-rounder
 *   H.Tank  Vehicle    300     46     20   250  slow, tough, hits hard
 */
object Units {
    val RIFLE      = UnitType("Rifle",  50,  8,  2,  40, 90f,  60f, 0.6f, false)
    val ROCKET     = UnitType("Rocket", 80, 16,  3,  35, 70f, 150f, 1.0f, false)
    val LIGHT_TANK = UnitType("L.Tank", 150, 26, 10, 120, 60f, 120f, 1.1f, true)
    val HEAVY_TANK = UnitType("H.Tank", 300, 46, 20, 250, 40f, 150f, 1.4f, true)

    /** Order shown on the deploy bar. */
    val ALL = listOf(RIFLE, ROCKET, LIGHT_TANK, HEAVY_TANK)
}

/** A live unit on the battlefield. */
class GameUnit(
    val type: UnitType,
    val side: Side,
    var x: Float,
    val y: Float
) {
    var hp: Int = type.maxHp
    var cooldown: Float = 0f

    val alive: Boolean get() = hp > 0

    /** Apply an incoming hit. Armor soaks damage, but every hit lands for at least 1. */
    fun takeDamage(power: Int) {
        hp -= maxOf(1, power - type.armor)
    }
}
