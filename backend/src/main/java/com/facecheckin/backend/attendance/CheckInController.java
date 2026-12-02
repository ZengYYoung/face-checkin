package com.facecheckin.backend.attendance;

import java.io.IOException;
import java.util.List;

import com.facecheckin.backend.api.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class CheckInController {

    private final CheckInService checkIns;

    CheckInController(CheckInService checkIns) {
        this.checkIns = checkIns;
    }

    @PostMapping(path = "/api/v1/check-ins", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<CheckInResult> submit(@RequestParam("photo") List<MultipartFile> uploads,
            @RequestParam("requestId") String requestId, HttpServletRequest request) throws IOException {
        ApiException.requireSameOrigin(request);
        var submitted = checkIns.submit(requestId, uploads, CheckInArrivalFilter.receivedAt(request));
        var status = submitted.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(submitted.result());
    }
}
