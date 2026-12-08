package com.dannylombardo.gpstracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Trip::class, RoutePoint::class, FuelUp::class, Car::class], version = 9, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao

    abstract fun fuelUpDao(): FuelUpDao

    abstract fun carDao(): CarDao

    companion object {
        /** Adds top speed and the "who was driving?" answer to trips. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN topSpeedMetersPerSecond REAL")
                db.execSQL("ALTER TABLE trips ADD COLUMN isMine INTEGER")
            }
        }

        /** Adds fill-ups at the pump. Existing drives are untouched. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS fuel_ups (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "time INTEGER NOT NULL, " +
                        "litres REAL NOT NULL, " +
                        "pricePerLitre REAL NOT NULL, " +
                        "isFullTank INTEGER NOT NULL, " +
                        "stationName TEXT, " +
                        "latitude REAL, " +
                        "longitude REAL, " +
                        "tripId INTEGER)",
                )
            }
        }

        /** Adds cars. Every existing drive and fill-up moves into one starting car. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS cars (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "name TEXT NOT NULL)",
                )
                db.execSQL("INSERT INTO cars (id, name) VALUES (1, '${CarRepository.DEFAULT_NAME}')")
                db.execSQL("ALTER TABLE trips ADD COLUMN carId INTEGER")
                db.execSQL("ALTER TABLE fuel_ups ADD COLUMN carId INTEGER")
                db.execSQL("UPDATE trips SET carId = 1")
                db.execSQL("UPDATE fuel_ups SET carId = 1")
            }
        }

        /** Adds Recently deleted: a drive's bin date, null for every drive kept so far. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN deletedAt INTEGER")
            }
        }

        /** Adds Recently deleted for fill-ups, the same way as for drives. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fuel_ups ADD COLUMN deletedAt INTEGER")
            }
        }

        /** Adds trips typed in by hand: where they went between and the route worked out for them. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN isManual INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE trips ADD COLUMN fromPlace TEXT")
                db.execSQL("ALTER TABLE trips ADD COLUMN toPlace TEXT")
                db.execSQL("ALTER TABLE trips ADD COLUMN plannedRoute TEXT")
                db.execSQL("ALTER TABLE trips ADD COLUMN isRoundTrip INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Adds drives that weren't in any of your cars, which count towards nothing. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN notMyCar INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Before "Not my car" existed, "Someone else" was used for drives that weren't in
         * your car at all. Those older drives become "Not my car" so they stop counting
         * towards the car; "Someone else" drives from [NOT_MY_CAR_CUTOFF] on keep counting.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE trips SET notMyCar = 1 WHERE isMine = 0 AND notMyCar = 0 AND startTime < $NOT_MY_CAR_CUTOFF",
                )
            }
        }

        /** 8 Dec 2026, 18:47 UTC: when "Someone else" started meaning someone else in your car. */
        const val NOT_MY_CAR_CUTOFF = 1796755620000L

        /** A fresh install starts with one car, ready to rename. */
        private val seedFirstCar = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("INSERT INTO cars (id, name) VALUES (1, '${CarRepository.DEFAULT_NAME}')")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gps_tracker.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .addCallback(seedFirstCar)
                    .build().also { instance = it }
            }
    }
}
