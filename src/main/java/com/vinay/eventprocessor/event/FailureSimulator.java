package com.vinay.eventprocessor.event;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class FailureSimulator {

    // true = the card machine is broken (starts broken, so fail- orders fail)
    private final AtomicBoolean down = new AtomicBoolean(true);

    public boolean isDown() { return down.get(); }
    public void setDown(boolean value) { down.set(value); }
}