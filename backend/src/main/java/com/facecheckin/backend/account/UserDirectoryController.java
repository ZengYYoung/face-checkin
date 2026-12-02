package com.facecheckin.backend.account;

import com.facecheckin.backend.api.ApiException;
import com.facecheckin.backend.api.PageRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class UserDirectoryController {

    private final SessionService sessions;
    private final AccountMapper accounts;

    UserDirectoryController(SessionService sessions, AccountMapper accounts) {
        this.sessions = sessions;
        this.accounts = accounts;
    }

    @GetMapping("/api/v1/users")
    @Transactional(readOnly = true)
    ResponseEntity<PageRequest.Result<UserResponse>> list(@RequestParam(required = false) String studentNo,
            @RequestParam(required = false) String page, @RequestParam(required = false) String size,
            HttpServletRequest request) {
        if (!sessions.requireUser(request).administrator()) {
            throw ApiException.forbidden("只有管理员可以浏览人员照片库。");
        }
        PageRequest.validateStudentNo(studentNo);
        var paging = PageRequest.parse(page, size);
        long total = accounts.countStudents(studentNo);
        var items = accounts.findStudents(studentNo, paging.size(), paging.offset()).stream()
                .map(AccountMapper.Account::toResponse).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(paging.result(items, total));
    }
}
