import com.sun.jna.Native;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

public class CheckJar {

    private static final List<String> SHIPPED = List.of(
            "com/sun/jna/linux-x86-64/libjnidispatch.so",
            "com/sun/jna/win32-x86-64/jnidispatch.dll",
            "org/sqlite/native/Linux/x86_64/libsqlitejdbc.so",
            "org/sqlite/native/Windows/x86_64/sqlitejdbc.dll");

    public static void main(String[] args) throws Exception {
        Path jar = Path.of(Native.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<String> libraries;
        try (JarFile file = new JarFile(jar.toFile())) {
            libraries = file.stream().map(ZipEntry::getName)
                    .filter(name -> name.matches("org/sqlite/native/.*[^/]|com/sun/jna/.*jnidispatch[^/]*"))
                    .sorted().toList();
        }
        if (!libraries.equals(SHIPPED)) {
            System.err.println(jar.getFileName() + " should have the SQLite and JNA libraries of 64-bit Windows "
                    + "and Linux and no others. It has " + libraries);
            System.exit(1);
        }
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement statement = connection.createStatement();
             ResultSet version = statement.executeQuery("SELECT sqlite_version()")) {
            version.next();
            System.out.println("SQLite " + version.getString(1) + " and JNA (" + Native.POINTER_SIZE * 8
                    + "-bit) load from " + jar.getFileName());
        }
    }
}
