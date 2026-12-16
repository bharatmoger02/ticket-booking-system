package com.bharat.ticketbook.catalog;

import com.bharat.ticketbook.common.error.ConflictException;
import com.bharat.ticketbook.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ScreenService {

    private static final int DEFAULT_CLEANING_BUFFER_MINUTES = 15;

    private final ScreenRepository screenRepository;
    private final VenueRepository venueRepository;

    @Transactional
    public ScreenResponse create(ScreenRequest request) {
        Venue venue = venueRepository.findById(request.venueId())
                .orElseThrow(() -> new NotFoundException("Venue not found"));

        Screen screen = new Screen(request.name(), venue);
        screen.setCleaningBufferMinutes(bufferOrDefault(request));
        return ScreenResponse.from(screenRepository.saveAndFlush(screen));
    }

    @Transactional
    public ScreenResponse update(Long id, ScreenRequest request) {
        Screen screen = screenRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Screen not found"));

        if (!Objects.equals(screen.getVenue().getId(), request.venueId())) {
            throw new ConflictException("A screen cannot be moved to another venue");
        }

        screen.setName(request.name());
        screen.setCleaningBufferMinutes(bufferOrDefault(request));
        screenRepository.flush();
        return ScreenResponse.from(screen);
    }

    private static int bufferOrDefault(ScreenRequest request) {
        return request.cleaningBufferMinutes() != null
                ? request.cleaningBufferMinutes()
                : DEFAULT_CLEANING_BUFFER_MINUTES;
    }


}