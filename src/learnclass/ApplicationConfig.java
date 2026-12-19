package learnclass;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** UTF-8 local properties, with existing environment variables taking precedence. */
final class ApplicationConfig {
    private ApplicationConfig() { }
    static String required(String name) {
        String value=System.getenv(name);
        if (value!=null && !value.isBlank()) { return value; }
        String prefix=name.startsWith("LEARNCLASS_TEST_DB_") ? "LEARNCLASS_TEST_DB_"
                : name.startsWith("LEARNCLASS_DCL_DB_") ? "LEARNCLASS_DCL_DB_" : "LEARNCLASS_DB_";
        String key=(prefix.equals("LEARNCLASS_TEST_DB_") ? "test.db." : prefix.equals("LEARNCLASS_DCL_DB_") ? "dcl.db." : "db.")
                +name.substring(prefix.length()).toLowerCase(java.util.Locale.ROOT);
        Path file=Path.of(System.getProperty("learnclass.config","config/application.properties"));
        if (Files.exists(file)) {
            var properties=new Properties();
            try(var reader=Files.newBufferedReader(file,StandardCharsets.UTF_8)) { properties.load(reader); }
            catch(IOException | IllegalArgumentException error) { throw new IllegalArgumentException("Cannot read the local UTF-8 connection properties file"); }
            value=properties.getProperty(key);
            if (value!=null && !value.isBlank()) { return value; }
        }
        throw new IllegalArgumentException("Set "+name+" or property "+key+" in config/application.properties (copy the .example file first)");
    }
}
