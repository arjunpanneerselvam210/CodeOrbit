package com.codeorbit;

import com.codeorbit.platform.Platform;
import org.springframework.jdbc.core.JdbcTemplate;

public final class TestPlatforms {
    private TestPlatforms() {}
    public static void connect(JdbcTemplate db, long user, Platform platform) {
        db.update("insert into platform_accounts (user_id, platform, platform_username, profile_url, verification_code, verification_status, connection_status, show_on_profile) values (?, ?, ?, ?, ?, 'VERIFIED', 'CONNECTED', true)",
                user, platform.name(), "testuser", platform.profileUrl("testuser"), "test-code");
    }
    public static void connectAll(JdbcTemplate db, long user) {
        for (Platform p : Platform.values()) connect(db, user, p);
    }
}
