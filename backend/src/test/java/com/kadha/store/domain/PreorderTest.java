package com.kadha.store.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PreorderTest {

    @Test
    void productDefaultsToNoPreorderAndTwelveDays() {
        Product p = new Product();
        assertFalse(p.isPreorderEnabled());
        assertEquals(12, p.getPreorderLeadDays());
    }

    @Test
    void orderWithoutTypeIsStandard() {
        StoreOrder o = new StoreOrder();
        assertEquals("STANDARD", o.getOrderType());
        assertFalse(o.isPreorder());
        o.setOrderType("PREORDER");
        assertTrue(o.isPreorder());
    }

    @Test
    void oldLinesAreNotPreorders() {
        OrderLine line = new OrderLine();
        assertFalse(line.isPreorder());
        line.setPreorder(true);
        assertTrue(line.isPreorder());
    }
}
