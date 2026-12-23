package com.car.kitkatlauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CarLoadErrorPolicyTest {

    @Test
    public void rejectedLinksFailFastOthersAreRetried() {
        for (int code : new int[]{403, 404, 410, 416}) assertTrue(CarLoadErrorPolicy.isLinkRejected(code));
        for (int code : new int[]{429, 500, 502, 503}) assertFalse(CarLoadErrorPolicy.isLinkRejected(code));
    }

    @Test
    public void retryDelayGrowsThenStaysAtFiveSeconds() {
        assertEquals(500L, CarLoadErrorPolicy.retryDelayMs(1));
        assertEquals(1000L, CarLoadErrorPolicy.retryDelayMs(2));
        assertEquals(4000L, CarLoadErrorPolicy.retryDelayMs(4));
        assertEquals(5000L, CarLoadErrorPolicy.retryDelayMs(5));
        assertEquals(5000L, CarLoadErrorPolicy.retryDelayMs(50));
    }
}
