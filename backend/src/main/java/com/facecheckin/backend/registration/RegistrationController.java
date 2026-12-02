package com.facecheckin.backend.registration;

import java.io.IOException;
import java.util.List;

import com.facecheckin.backend.account.UserResponse;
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
class RegistrationController {

    private final RegistrationService registrationService;

    RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping(path = "/api/v1/users", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<UserResponse> register(
            @RequestParam("studentNo") String studentNo,
            @RequestParam("name") String name,
            @RequestParam("password") String password,
            @RequestParam("photo") List<MultipartFile> photos,
            HttpServletRequest request) throws IOException {
        ApiException.requireSameOrigin(request);
        var result = registrationService.register(studentNo, name, password, photos);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(result);
    }
}
