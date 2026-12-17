package ir.amirbahadoramiri.passguard;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * One saved password. The {@link #password} field holds the value produced by
 * {@link CryptoHelper#encrypt(String)}, never the plaintext.
 */
@Entity(tableName = "passwords")
public class PasswordEntry {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public String label;

    public String password;

    public long createdAt;
}
