package com.bharat.ticketbook.catalog;

import com.bharat.ticketbook.common.error.ConflictException;
import com.bharat.ticketbook.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import org.springframework.data.domain.Sort;
import java.util.List;

@Service
@RequiredArgsConstructor
public class VenueService {

    private final VenueRepository venueRepository;
    private final CityRepository cityRepository;

    @Transactional
    public VenueResponse create(VenueRequest request) {
        City city = cityRepository.findById(request.cityId())
                .orElseThrow(() -> new NotFoundException("City not found"));

        Venue venue = venueRepository.saveAndFlush(new Venue(request.name(), request.address(), city));
        return VenueResponse.from(venue);
    }

    @Transactional(readOnly = true)
    public List<VenueResponse> list() {
        return venueRepository.findAll(Sort.by("name")).stream().map(VenueResponse::from).toList();
    }

    @Transactional
    public VenueResponse update(Long id, VenueRequest request) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Venue not found"));

        if (!Objects.equals(venue.getCity().getId(), request.cityId())) {
            throw new ConflictException("A venue cannot be moved to another city");
        }

        venue.setName(request.name());
        venue.setAddress(request.address());
        venueRepository.flush();
        return VenueResponse.from(venue);
    }
}