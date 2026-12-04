package com.github.tvbox.osc.cache

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

/**
 * 类描述:
 *
 * @author pj567
 * @since 2020/5/15
 */
@Dao
interface CacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun save(cache: Cache): Long

    @Query("select *from cache where `key`=:key")
    fun getCache(key: String): Cache?

    @Query("SELECT * FROM cache WHERE length(`key`) = 32 AND length(data) BETWEEN 45 AND 100")
    fun getProgressCandidates(): List<Cache>

    @Query("SELECT * FROM cache WHERE `key` LIKE 'local:%'")
    fun getLocalProgress(): List<Cache>

    @Query("SELECT * FROM cache WHERE length(`key`) = 32")
    fun syncCandidates(): List<Cache>

    @Delete
    fun delete(cache: Cache): Int

    @Update(onConflict = OnConflictStrategy.REPLACE)
    fun update(cache: Cache): Int
}
