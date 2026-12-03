package com.codeorbit.problem;

import java.util.List;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class TopicSeed {
    @Bean ApplicationRunner seedTopics(JdbcTemplate db) {
        var names = List.of("Arrays", "Strings", "Hashing", "Two Pointers", "Sliding Window",
                "Binary Search", "Linked List", "Stack", "Queue", "Trees", "Graphs",
                "Dynamic Programming", "Greedy", "Backtracking", "Heap", "Recursion", "Sorting");
        return args -> {
            for (String name : names) {
                db.update("insert into topics (name) values (?) on conflict do nothing", name);
            }
        };
    }
}
