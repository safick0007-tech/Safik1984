package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ObscuraDao {

    // Cookies (cookies.rs)
    @Query("SELECT * FROM cookies ORDER BY createdAt DESC")
    fun observeCookies(): Flow<List<CookieEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCookie(cookie: CookieEntity)

    @Query("DELETE FROM cookies WHERE id = :id")
    suspend fun deleteCookie(id: Long)

    @Query("DELETE FROM cookies")
    suspend fun clearCookies()

    // Browsing History
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 100")
    fun observeHistory(): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: HistoryEntity)

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    // Extracted Data Vault (indexed_db.rs)
    @Query("SELECT * FROM extracted_items ORDER BY createdAt DESC LIMIT 100")
    fun observeExtractedItems(): Flow<List<ExtractedItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExtractedItem(item: ExtractedItemEntity)

    @Query("DELETE FROM extracted_items WHERE id = :id")
    suspend fun deleteExtractedItem(id: Long)

    @Query("DELETE FROM extracted_items")
    suspend fun clearExtractedItems()

    // Request Interceptor Rules (interceptor.rs)
    @Query("SELECT * FROM interceptor_rules ORDER BY createdAt DESC")
    fun observeInterceptorRules(): Flow<List<InterceptorRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInterceptorRule(rule: InterceptorRuleEntity)

    @Query("UPDATE interceptor_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun toggleInterceptorRule(id: Long, enabled: Boolean)

    @Query("DELETE FROM interceptor_rules WHERE id = :id")
    suspend fun deleteInterceptorRule(id: Long)
}
