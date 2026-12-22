package sentinelpay.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the analyst account once. The hyphen means nobody can register this name. */
@Component
class AnalystSeed implements ApplicationRunner {
    private final Repos.Users users;
    private final PasswordEncoder passwords;
    private final String password;

    AnalystSeed(Repos.Users users, PasswordEncoder passwords, @Value("${app.analyst-password}") String password) {
        this.users = users;
        this.passwords = passwords;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsById("fraud-analyst")) return;
        if (password.length() < 8) throw new IllegalStateException("ANALYST_PASSWORD is too short");
        var user = new Model.User("fraud-analyst", passwords.encode(password));
        user.role = "ANALYST";
        users.save(user);
    }
}
