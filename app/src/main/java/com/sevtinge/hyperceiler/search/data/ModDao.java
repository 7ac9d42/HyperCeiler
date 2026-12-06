package com.sevtinge.hyperceiler.search.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface ModDao {
    @Insert
    void insertAll(List<ModEntity> mods);

    @Query("DELETE FROM mods")
    void deleteAll();

    @Query("SELECT mods.* FROM mods " +
        "JOIN mods_fts ON (mods.id = mods_fts.rowid) " +
        "WHERE mods_fts MATCH :query " +
        "ORDER BY mods.groupName ASC, mods.item_order ASC")
    List<ModEntity> search(String query);

    @Query("SELECT * FROM mods WHERE title LIKE '%' || :query || '%'")
    List<ModEntity> searchTitleSubstring(String query);
}
