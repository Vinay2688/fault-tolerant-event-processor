package com.vinay.eventprocessor.event;

import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/admin/simulator")
public class SimulatorController {

    private final FailureSimulator simulator;

    public SimulatorController(FailureSimulator simulator) {
        this.simulator = simulator;
    }

    @PostMapping("/fix")
    public Map<String, Boolean> fix() {
        simulator.setDown(false);
        return Map.of("down", false);
    }

    @PostMapping("/break")
    public Map<String, Boolean> breakIt() {
        simulator.setDown(true);
        return Map.of("down", true);
    }

    @GetMapping
    public Map<String, Boolean> status() {
        return Map.of("down", simulator.isDown());
    }
}