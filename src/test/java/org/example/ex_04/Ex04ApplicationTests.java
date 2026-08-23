package org.example.ex_04;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Disabled in CI/unit test phase unless live PostgreSQL/pgvector instance is provisioned")
class Ex04ApplicationTests {

    @Test
    void contextLoads() {
    }

}
