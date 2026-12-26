package com.mehrshadmatinfar.sparecontacts.data

import androidx.room.*

/**
 * Contacts remain exclusively in this private Room database. Never insert into ContactsContract or
 * use a system contact sync adapter.
 */
@Entity(tableName = "spare_contacts")
data class SpareContact(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val category: String = "Other",
    val notes: String = "",
    val instagram: String = "",
    val telegram: String = "",
    // Kept in the original column to preserve v1 data. New photos are bounded JPEGs.
    @ColumnInfo(name = "photoUri") val photo: String? = null,
    @ColumnInfo(defaultValue = "''") val email: String = "",
    val birthYear: Int? = null,
    val birthMonth: Int? = null,
    val birthDay: Int? = null,
    val birthCalendar: String = "GREGORIAN",
    val favorite: Boolean = false,
    @ColumnInfo(defaultValue = "''") val nickname: String = "",
    @ColumnInfo(defaultValue = "''") val job: String = "",
    @ColumnInfo(defaultValue = "0") val company: Boolean = false,
)

@Dao
interface ContactDao {
    @Query("SELECT * FROM spare_contacts ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): kotlinx.coroutines.flow.Flow<List<SpareContact>>

    @Query("SELECT * FROM spare_contacts ORDER BY name COLLATE NOCASE ASC")
    suspend fun all(): List<SpareContact>

    @Insert suspend fun insertAll(people: List<SpareContact>)

    @Upsert suspend fun upsert(contact: SpareContact): Long

    @Query("DELETE FROM spare_contacts WHERE id = :id") suspend fun delete(id: Long)
}

@Database(entities = [SpareContact::class], version = 4, exportSchema = false)
abstract class ContactsDatabase : RoomDatabase() {
    abstract fun contacts(): ContactDao

    companion object {
        internal val fieldsMigration =
            object : androidx.room.migration.Migration(2, 3) {
                override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE spare_contacts ADD COLUMN nickname TEXT NOT NULL DEFAULT ''"
                    )
                    db.execSQL("ALTER TABLE spare_contacts ADD COLUMN job TEXT NOT NULL DEFAULT ''")
                }
            }
        internal val companyMigration =
            object : androidx.room.migration.Migration(3, 4) {
                override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE spare_contacts ADD COLUMN company INTEGER NOT NULL DEFAULT 0"
                    )
                }
            }
        @Volatile private var instance: ContactsDatabase? = null

        fun get(context: android.content.Context): ContactsDatabase =
            instance
                ?: synchronized(this) {
                    instance
                        ?: Room.databaseBuilder(
                                context.applicationContext,
                                ContactsDatabase::class.java,
                                "spare_contacts.db",
                            )
                            .addMigrations(
                                object : androidx.room.migration.Migration(1, 2) {
                                    override fun migrate(
                                        db: androidx.sqlite.db.SupportSQLiteDatabase
                                    ) {
                                        db.execSQL(
                                            "ALTER TABLE spare_contacts ADD COLUMN email TEXT NOT NULL DEFAULT ''"
                                        )
                                    }
                                },
                                fieldsMigration,
                                companyMigration,
                            )
                            .build()
                            .also { instance = it }
                }
    }
}
