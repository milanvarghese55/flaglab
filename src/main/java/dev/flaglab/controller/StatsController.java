package dev.flaglab.controller;

import dev.flaglab.engine.StatisticalEngine;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/stats")
@Tag(name = "Statistics")
public class StatsController {

    private final StatisticalEngine statisticalEngine;

    public StatsController(StatisticalEngine statisticalEngine) {
        this.statisticalEngine = statisticalEngine;
    }

    @GetMapping("/sample-size")
    public Map<String, Object> sampleSize(
            @RequestParam double baselineRate,
            @RequestParam double mde,
            @RequestParam(defaultValue = "false") boolean relative,
            @RequestParam(defaultValue = "0.05") double alpha,
            @RequestParam(defaultValue = "0.80") double power
    ) {
        StatisticalEngine.SampleSizeResult result = statisticalEngine.sampleSize(baselineRate, mde, relative, alpha, power);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("baselineRate", result.baselineRate());
        body.put("treatmentRate", result.treatmentRate());
        body.put("absoluteMde", result.absoluteMde());
        body.put("alpha", result.alpha());
        body.put("power", result.power());
        body.put("sampleSizePerArm", result.sampleSizePerArm());
        body.put("totalSampleSize", result.totalSampleSize());
        return body;
    }
}
