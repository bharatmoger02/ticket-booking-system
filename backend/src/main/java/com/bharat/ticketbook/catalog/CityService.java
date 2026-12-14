package com.bharat.ticketbook.catalog;

import com.bharat.ticketbook.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CityService {

    private final CityRepository cityRepository;

    @Transactional(readOnly = true)
    public List<CityResponse> list() {
        return cityRepository.findAll(Sort.by("state", "name")).stream()
                .map(CityResponse::from)
                .toList();
    }

    @Transactional
    public CityResponse create(CityRequest request) {
        City city = cityRepository.saveAndFlush(new City(request.name(), request.state()));
        return CityResponse.from(city);
    }

    @Transactional
    public CityResponse update(Long id, CityRequest request) {
        City city = cityRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("City not found"));
        city.setName(request.name());
        city.setState(request.state());
        cityRepository.flush();   // hit the unique constraint here, inside the service, not at commit
        return CityResponse.from(city);
    }
}