package net.grandou.rappels.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import java.time.LocalDate
import java.time.LocalTime

/** "Wall-clock" dates and times stored as ISO 8601 text. Enumerations are stored as text by Room. */
class Converters {
    @TypeConverter fun dateToString(d: LocalDate?): String? = d?.toString()
    @TypeConverter fun stringToDate(s: String?): LocalDate? = s?.let(LocalDate::parse)
    @TypeConverter fun timeToString(t: LocalTime?): String? = t?.toString()
    @TypeConverter fun stringToTime(s: String?): LocalTime? = s?.let(LocalTime::parse)
}

@DeleteColumn(tableName = "item", columnName = "photo_path")
class DropPhotoPath : AutoMigrationSpec

@DeleteColumn(tableName = "stock_movement", columnName = "schedule_time_id")
@DeleteColumn(tableName = "stock_movement", columnName = "scheduled_date")
class DropMovementCard : AutoMigrationSpec

/** The user's data database. Separate from the future BDPM database (read-only, embedded). */
@Database(
    entities = [Item::class, Schedule::class, ScheduleTime::class, Occurrence::class, StockMovement::class],
    version = 7,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // item.icon added
        AutoMigration(from = 2, to = 3, spec = DropPhotoPath::class), // item.photo_path removed
        AutoMigration(from = 3, to = 4), // item.stock_mode added
        AutoMigration(from = 4, to = 5), // stock_movement.schedule_time_id and scheduled_date added
        AutoMigration(from = 5, to = 6, spec = DropMovementCard::class), // ... and removed: the card is the occurrence
        AutoMigration(from = 6, to = 7), // item.alert_stock added
    ],
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun items(): ItemDao
    abstract fun schedules(): ScheduleDao
    abstract fun occurrences(): OccurrenceDao
    abstract fun stock(): StockDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "user.db")
                .build().also { instance = it }
        }
    }
}
