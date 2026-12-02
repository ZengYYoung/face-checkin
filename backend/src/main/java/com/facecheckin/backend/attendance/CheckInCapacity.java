package com.facecheckin.backend.attendance;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import com.facecheckin.backend.api.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Component
class CheckInCapacity {

    private final Semaphore requests;
    private final Semaphore workers;
    private final long waitMillis;

    CheckInCapacity(@Value("${face-checkin.check-in.workers}") int workers,
            @Value("${face-checkin.check-in.queue}") int queue,
            @Value("${face-checkin.check-in.wait-ms}") long waitMillis) {
        Assert.isTrue(workers > 0 && queue >= 0 && waitMillis >= 0, "Invalid check-in capacity configuration");
        this.requests = new Semaphore(Math.addExact(workers, queue));
        this.workers = new Semaphore(workers, true);
        this.waitMillis = waitMillis;
    }

    <T> T submit(Supplier<T> operation) {
        try {
            if (!workers.tryAcquire(waitMillis, TimeUnit.MILLISECONDS)) {
                throw ApiException.rateLimited();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw ApiException.faceServiceUnavailable();
        }
        try {
            return operation.get();
        } finally {
            workers.release();
        }
    }

    void enter() {
        if (!requests.tryAcquire()) {
            throw ApiException.rateLimited();
        }
    }

    void leave() {
        requests.release();
    }
}
