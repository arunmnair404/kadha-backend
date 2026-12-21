package com.kadha.store.service;

import com.kadha.store.domain.Product;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PopularityTest {

    @Test
    void scoreWeighsOrdersWishesAndViews() {
        // 2 orders x 5 + 1 wish x 2 + 100 views / 50 = 14
        assertEquals(14.0, Popularity.score(2, 1, 100), 0.0001);
    }

    @Test
    void scoreIsZeroWithoutActivity() {
        assertEquals(0.0, Popularity.score(0, 0, 0), 0.0001);
    }

    @Test
    void topIdsSkipsZeroScoresAndKeepsTheHighest() {
        Product a = product("a", 10);
        Product b = product("b", 30);
        Product c = product("c", 0);
        Product d = product("d", 20);

        var top = Popularity.topIds(List.of(a, b, c, d), 2);

        assertEquals(2, top.size());
        assertTrue(top.contains("b"));
        assertTrue(top.contains("d"));
    }

    private static Product product(String id, double score) {
        Product p = new Product();
        p.setId(id);
        p.setPopularityScore(score);
        return p;
    }
}
