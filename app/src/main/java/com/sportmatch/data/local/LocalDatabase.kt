package com.sportmatch.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.TypeConverters as RoomTypeConverters
import com.sportmatch.domain.model.Booking
import com.sportmatch.domain.model.Game
import com.sportmatch.domain.model.Rating
import com.sportmatch.domain.model.TeamAssignment
import com.sportmatch.domain.model.User

@Database(
    entities = [User::class, Game::class, Booking::class, Rating::class, TeamAssignment::class],
    version = 7,
    exportSchema = false
)
@RoomTypeConverters(TypeConverters::class)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun gameDao(): GameDao
    abstract fun bookingDao(): BookingDao
    abstract fun ratingDao(): RatingDao
    abstract fun teamAssignmentDao(): TeamAssignmentDao

    companion object {
        @Volatile private var instance: LocalDatabase? = null

        fun getDatabase(context: Context): LocalDatabase {
            return instance ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    LocalDatabase::class.java,
                    "sportmatch_local_db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .addMigrations(MIGRATION_4_5)
                    .addMigrations(MIGRATION_5_6)
                    .addMigrations(MIGRATION_6_7)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profiles ADD COLUMN is_owner INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profiles ADD COLUMN nickname TEXT")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profiles ADD COLUMN public_id TEXT")
                db.execSQL(
                    "UPDATE profiles SET public_id = nickname, nickname = NULL " +
                        "WHERE public_id IS NULL AND nickname IS NOT NULL"
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN venue_name TEXT")
                db.execSQL("ALTER TABLE games ADD COLUMN venue_address TEXT")
                db.execSQL("ALTER TABLE games ADD COLUMN venue_city TEXT")
            }
        }
    }
}

@Dao
interface UserDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(user: User)

    @Query("SELECT * FROM profiles LIMIT 1")
    suspend fun getCurrentUser(): User?
}

@Dao
interface GameDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(game: Game)

    @Query("SELECT * FROM games WHERE id = :id")
    suspend fun getGameById(id: String): Game?

    @Query("SELECT * FROM games WHERE status = 'open'")
    suspend fun getAllActiveGames(): List<Game>
}

@Dao
interface BookingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(booking: Booking)

    @Query("SELECT * FROM bookings WHERE user_id = :userId")
    suspend fun getBookingsForUser(userId: String): List<Booking>

    @Query("DELETE FROM bookings WHERE id = :id")
    suspend fun deleteBooking(id: String)
}

@Dao
interface RatingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(rating: Rating)

    @Query("SELECT * FROM ratings WHERE game_id = :gameId")
    suspend fun getRatingsForGame(gameId: String): List<Rating>

    @Query("SELECT AVG(score) FROM ratings WHERE rated_user_id = :userId")
    suspend fun getUserRating(userId: String): Double?
}

@Dao
interface TeamAssignmentDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(assignment: TeamAssignment)

    @Query("SELECT * FROM team_assignments WHERE game_id = :gameId")
    suspend fun getTeamAssignmentsForGame(gameId: String): List<TeamAssignment>

    @Query("DELETE FROM team_assignments WHERE game_id = :gameId")
    suspend fun deleteTeamAssignmentsForGame(gameId: String)
}