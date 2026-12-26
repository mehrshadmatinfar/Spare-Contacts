package com.mehrshadmatinfar.sparecontacts.data

import androidx.room.*

/**
 * Contacts remain exclusively in this private Room database.
 * Never insert into ContactsContract or use a system contact sync adapter.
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
    val photoUri: String? = null,
    val birthYear: Int? = null,
    val birthMonth: Int? = null,
    val birthDay: Int? = null,
    val birthCalendar: String = "GREGORIAN",
    val favorite: Boolean = false
)

@Dao
interface ContactDao {
    @Query("SELECT * FROM spare_contacts ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): kotlinx.coroutines.flow.Flow<List<SpareContact>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(contact: SpareContact): Long

    @Query("DELETE FROM spare_contacts WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [SpareContact::class], version = 1, exportSchema = false)
abstract class ContactsDatabase : RoomDatabase() {
    abstract fun contacts(): ContactDao

    companion object {
        @Volatile private var instance: ContactsDatabase? = null
        fun get(context: android.content.Context): ContactsDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ContactsDatabase::class.java, "spare_contacts.db"
                ).build().also { instance = it }
            }
    }
}
