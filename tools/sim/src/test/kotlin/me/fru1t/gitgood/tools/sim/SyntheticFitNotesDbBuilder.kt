package me.fru1t.gitgood.tools.sim

import java.io.File
import java.sql.DriverManager

/** Builds synthetic `.fitnotes` SQLite databases strictly inside temp dirs (zero PII). */
internal object SyntheticFitNotesDbBuilder {

  fun buildFullDatabase(dbFile: File) {
    Class.forName("org.sqlite.JDBC")
    DriverManager.getConnection("jdbc:sqlite:${dbFile.toPath().toAbsolutePath().normalize()}").use { conn ->
      conn.createStatement().use { st ->
        st.executeUpdate("CREATE TABLE settings (_id INTEGER PRIMARY KEY, metric INTEGER NOT NULL)")
        st.executeUpdate("INSERT INTO settings VALUES (1, 0)")

        st.executeUpdate("CREATE TABLE Category (_id INTEGER PRIMARY KEY, name TEXT NOT NULL)")
        st.executeUpdate("INSERT INTO Category VALUES (1, 'Chest'), (2, 'Back'), (3, 'Legs'), (4, 'Cardio')")

        st.executeUpdate(
          "CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT NOT NULL, category_id INTEGER NOT NULL, " +
            "notes TEXT, weight_increment REAL, default_rest_time INTEGER, weight_unit_id INTEGER NOT NULL DEFAULT 0)",
        )
        st.executeUpdate("INSERT INTO exercise VALUES (1, 'Barbell Bench Press', 1, 'Pause at chest', 2.5, 120, 0)")
        st.executeUpdate("INSERT INTO exercise VALUES (2, 'Synthetic Cable Row', 2, 'Squeeze lats', 5.0, 90, 2)")
        st.executeUpdate("INSERT INTO exercise VALUES (3, 'Barbell Squat', 3, NULL, 2.5, 150, 1)")
        st.executeUpdate("INSERT INTO exercise VALUES (4, 'Synthetic Jog', 4, NULL, NULL, NULL, 0)")

        st.executeUpdate(
          "CREATE TABLE training_log (_id INTEGER PRIMARY KEY, exercise_id INTEGER NOT NULL, date TEXT NOT NULL, " +
            "metric_weight REAL NOT NULL, reps INTEGER NOT NULL, unit INTEGER NOT NULL DEFAULT 0, " +
            "distance REAL NOT NULL DEFAULT 0, duration_seconds INTEGER NOT NULL DEFAULT 0)",
        )
        // Day 1: warmup (<65% of 80kg) + working sets + superset between Bench & Row
        st.executeUpdate("INSERT INTO training_log VALUES (1, 1, '2026-01-05', 40.0, 10, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (2, 1, '2026-01-05', 80.0, 8, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (3, 1, '2026-01-05', 80.0, 8, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (4, 2, '2026-01-05', 60.0, 10, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (5, 2, '2026-01-05', 60.0, 10, 0, 0, 0)")

        // Day 2: Squat + Jog (distance in miles, unit code 3)
        st.executeUpdate("INSERT INTO training_log VALUES (6, 3, '2026-01-07', 100.0, 5, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (7, 3, '2026-01-07', 100.0, 5, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (8, 4, '2026-01-07', 0.0, 0, 3, 2.0, 900)")

        // Day 3: Progressive overload Bench + Row
        st.executeUpdate("INSERT INTO training_log VALUES (9, 1, '2026-01-09', 45.0, 8, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (10, 1, '2026-01-09', 82.5, 8, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (11, 1, '2026-01-09', 82.5, 9, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (12, 2, '2026-01-09', 62.5, 10, 0, 0, 0)")

        // Set comment (owner_type_id=1) and exercise-date comment (owner_type_id=2)
        st.executeUpdate("CREATE TABLE Comment (_id INTEGER PRIMARY KEY, date TEXT NOT NULL, owner_type_id INTEGER NOT NULL, owner_id INTEGER NOT NULL, comment TEXT NOT NULL)")
        st.executeUpdate("INSERT INTO Comment VALUES (1, '2026-01-05', 1, 2, 'Crisp bar speed')")
        st.executeUpdate("INSERT INTO Comment VALUES (2, '2026-01-05', 2, 2, 'Controlled eccentric')")

        st.executeUpdate("CREATE TABLE WorkoutComment (_id INTEGER PRIMARY KEY, date TEXT NOT NULL, comment TEXT NOT NULL)")
        st.executeUpdate("INSERT INTO WorkoutComment VALUES (1, '2026-01-05', 'High energy opener')")
        st.executeUpdate("INSERT INTO WorkoutComment VALUES (2, '2026-01-09', 'Solid overload week')")

        st.executeUpdate("CREATE TABLE WorkoutTime (_id INTEGER PRIMARY KEY, workout_date TEXT NOT NULL, start_date_time TEXT NOT NULL, end_date_time TEXT NOT NULL)")
        st.executeUpdate("INSERT INTO WorkoutTime VALUES (1, '2026-01-05', '2026-01-05T08:00:00Z', '2026-01-05T08:50:00Z')")
        st.executeUpdate("INSERT INTO WorkoutTime VALUES (2, '2026-01-09', '2026-01-09T09:00:00Z', '2026-01-09T09:45:00Z')")

        st.executeUpdate("CREATE TABLE WorkoutGroup (_id INTEGER PRIMARY KEY, name TEXT NOT NULL, date TEXT NOT NULL, colour INTEGER NOT NULL)")
        st.executeUpdate("INSERT INTO WorkoutGroup VALUES (10, 'Pair A', '2026-01-05', 1)")
        st.executeUpdate("CREATE TABLE WorkoutGroupExercise (_id INTEGER PRIMARY KEY, exercise_id INTEGER NOT NULL, date TEXT NOT NULL, routine_section_id INTEGER NOT NULL, workout_group_id INTEGER NOT NULL)")
        st.executeUpdate("INSERT INTO WorkoutGroupExercise VALUES (1, 1, '2026-01-05', 1, 10)")
        st.executeUpdate("INSERT INTO WorkoutGroupExercise VALUES (2, 2, '2026-01-05', 1, 10)")

        st.executeUpdate("CREATE TABLE MeasurementUnit (_id INTEGER PRIMARY KEY, type INTEGER NOT NULL, long_name TEXT NOT NULL, short_name TEXT NOT NULL)")
        st.executeUpdate("INSERT INTO MeasurementUnit VALUES (2, 1, 'Kilograms', 'kgs'), (3, 1, 'Pounds', 'lbs'), (5, 2, 'Inches', 'in'), (6, 3, 'Percent', '%')")

        st.executeUpdate("CREATE TABLE Measurement (_id INTEGER PRIMARY KEY, name TEXT NOT NULL, unit_id INTEGER NOT NULL)")
        st.executeUpdate("INSERT INTO Measurement VALUES (1, 'Bodyweight', 3), (2, 'Body Weight', 2), (3, 'Waist', 5), (4, 'Arm', 5), (5, 'Body Fat', 6)")

        st.executeUpdate("CREATE TABLE MeasurementRecord (_id INTEGER PRIMARY KEY, measurement_id INTEGER NOT NULL, date TEXT NOT NULL, time TEXT NOT NULL, value REAL NOT NULL, comment TEXT)")
        st.executeUpdate("INSERT INTO MeasurementRecord VALUES (1, 1, '2026-01-05', '07:15', 176.0, 'Morning')")
        st.executeUpdate("INSERT INTO MeasurementRecord VALUES (2, 2, '2026-01-08', '07:20:00', 80.1, NULL)")
        st.executeUpdate("INSERT INTO MeasurementRecord VALUES (3, 1, '2026-01-09', '07:10', 176.4, NULL)")
        // Non-bodyweight rows (must be ignored and counted!)
        st.executeUpdate("INSERT INTO MeasurementRecord VALUES (4, 3, '2026-01-05', '07:15', 32.0, NULL)")
        st.executeUpdate("INSERT INTO MeasurementRecord VALUES (5, 4, '2026-01-05', '07:15', 15.0, NULL)")
        st.executeUpdate("INSERT INTO MeasurementRecord VALUES (6, 5, '2026-01-05', '07:15', 14.0, NULL)")
      }
    }
  }

  fun buildLegacyBodyWeightDatabase(dbFile: File) {
    Class.forName("org.sqlite.JDBC")
    DriverManager.getConnection("jdbc:sqlite:${dbFile.toPath().toAbsolutePath().normalize()}").use { conn ->
      conn.createStatement().use { st ->
        st.executeUpdate("CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT NOT NULL)")
        st.executeUpdate("CREATE TABLE training_log (_id INTEGER PRIMARY KEY, exercise_id INTEGER NOT NULL, date TEXT NOT NULL, metric_weight REAL NOT NULL, reps INTEGER NOT NULL)")
        st.executeUpdate("CREATE TABLE BodyWeight (_id INTEGER PRIMARY KEY, date TEXT NOT NULL, body_weight_metric REAL NOT NULL, body_fat REAL NOT NULL, comments TEXT)")
        st.executeUpdate("INSERT INTO exercise VALUES (1, 'Synthetic Deadlift')")
        st.executeUpdate("INSERT INTO training_log VALUES (1, 1, '2026-02-01', 120.0, 5)")
        st.executeUpdate("INSERT INTO BodyWeight VALUES (1, '2026-02-01', 79.5, 13.0, 'Check-in')")
      }
    }
  }
}
