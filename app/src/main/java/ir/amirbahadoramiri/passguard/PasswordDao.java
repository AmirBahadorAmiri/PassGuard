package ir.amirbahadoramiri.passguard;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface PasswordDao {

    @Query("SELECT * FROM passwords ORDER BY createdAt DESC")
    List<PasswordEntry> getAll();

    @Insert
    long insert(PasswordEntry entry);

    @Insert
    void insertAll(List<PasswordEntry> entries);

    @Delete
    void delete(PasswordEntry entry);

    @Query("UPDATE passwords SET label = :label, password = :password WHERE id = :id")
    int updateEntry(long id, String label, String password);
}
