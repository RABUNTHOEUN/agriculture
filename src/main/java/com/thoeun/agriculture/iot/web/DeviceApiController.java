package com.thoeun.agriculture.iot.web;

import com.thoeun.agriculture.iot.dto.IotDtos.CommandResultRequest;
import com.thoeun.agriculture.iot.dto.IotDtos.IngestRequest;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.service.CommandService;
import com.thoeun.agriculture.iot.service.DeviceService;
import com.thoeun.agriculture.iot.service.IngestService;
import com.thoeun.agriculture.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.ACCEPTED;

/**
 * Called by the hardware, authenticated by {@link DeviceAuthFilter} (X-Device-Key):
 * <pre>
 * POST /api/v1/device/readings               {"readings":[{"metric":"soil_moisture","value":31.5,"unit":"%"}],"battery":87}
 * GET  /api/v1/device/commands               -> pending commands (marked as sent)
 * POST /api/v1/device/commands/{id}/result   {"status":"SUCCEEDED","data":{"waterUsed":420}}
 * </pre>
 */
@RestController
@RequestMapping("${api.prefix}/device")
@AllArgsConstructor
public class DeviceApiController {

    private final DeviceService devices;
    private final IngestService ingest;
    private final CommandService commands;

    @PostMapping("/readings")
    public ResponseEntity<ApiResponse> readings(@RequestAttribute(DeviceAuthFilter.DEVICE_ID_ATTRIBUTE) Long deviceId,
                                                @Valid @RequestBody IngestRequest request) {
        return ResponseEntity.status(ACCEPTED).body(new ApiResponse("Accepted", ingest.ingest(device(deviceId), request)));
    }

    @GetMapping("/commands")
    public ResponseEntity<ApiResponse> commands(@RequestAttribute(DeviceAuthFilter.DEVICE_ID_ATTRIBUTE) Long deviceId) {
        return ResponseEntity.ok(new ApiResponse("Success", commands.fetchPending(device(deviceId))));
    }

    @PostMapping("/commands/{commandId}/result")
    public ResponseEntity<ApiResponse> result(@RequestAttribute(DeviceAuthFilter.DEVICE_ID_ATTRIBUTE) Long deviceId,
                                              @PathVariable Long commandId, @Valid @RequestBody CommandResultRequest request) {
        return ResponseEntity.ok(new ApiResponse("Recorded", commands.complete(device(deviceId), commandId, request)));
    }

    // Loaded in this request's session, inside the device's organization
    private IotDevice device(Long deviceId) {
        return devices.getDevice(deviceId);
    }
}
