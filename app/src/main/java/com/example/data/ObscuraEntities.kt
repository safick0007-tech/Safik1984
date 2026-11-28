package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cookies")
data class CookieEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val domain: String,
    val name: String,
    val value: String,
    val path: String = "/",
    val isSecure: Boolean = true,
    val isHttpOnly: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val fetchSource: String,
    val statusCode: Int,
    val blockedTrackers: Int,
    val visitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "extracted_items")
data class ExtractedItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val format: String, // MD, JSON, TXT, AI, BATCH
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "interceptor_rules")
data class InterceptorRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // BLOCK_DOMAIN, BLOCK_KEYWORD, ADD_HEADER
    val pattern: String,
    val headerValue: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
