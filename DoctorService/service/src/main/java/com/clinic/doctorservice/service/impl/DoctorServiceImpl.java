package com.clinic.doctorservice.service.impl;

import com.clinic.doctorservice.config.CacheConfig;
import com.clinic.doctorservice.dao.DoctorDao;
import com.clinic.doctorservice.entity.Doctor;
import com.clinic.doctorservice.exception.DoctorNotFoundException;
import com.clinic.doctorservice.exception.EmailConflictException;
import com.clinic.doctorservice.mapper.DoctorMapper;
import com.clinic.doctorservice.service.DoctorService;
import com.clinic.doctorservice.service.dto.DoctorDto;
import com.clinic.doctorservice.service.dto.DoctorPage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class DoctorServiceImpl implements DoctorService {

    private final DoctorDao doctorDao;
    private final DoctorMapper doctorMapper;

    @Override
    public DoctorDto create(DoctorDto doctor) {
        try {
            Doctor created = doctorDao.create(doctorMapper.toEntity(doctor));
            log.info("Created doctor {}", created.getId());
            return doctorMapper.toDto(created);
        } catch (DuplicateKeyException ex) {
            throw new EmailConflictException(doctor.email());
        }
    }

    @Override
    @Cacheable(cacheNames = CacheConfig.DOCTORS_CACHE, key = "#id")
    public DoctorDto getById(Long id) {
        return doctorDao.findById(id)
                .map(doctorMapper::toDto)
                .orElseThrow(() -> new DoctorNotFoundException(id));
    }

    @Override
    public DoctorPage getDoctors(int page, int size, String name, String specialization) {
        long total = doctorDao.count(name, specialization);
        List<DoctorDto> content = total == 0
                ? List.of()
                // (long) cast before the multiply: page is only bounded by @Min(0), so an int
                // product wraps past ~21.5M pages and yields a negative or wrong offset
                : doctorDao.findPage(name, specialization, size, (long) page * size).stream()
                        .map(doctorMapper::toDto)
                        .toList();
        return new DoctorPage(content, page, size, total);
    }

    @Override
    @CacheEvict(cacheNames = CacheConfig.DOCTORS_CACHE, key = "#id")
    public DoctorDto update(Long id, DoctorDto doctor) {
        Doctor entity = doctorMapper.toEntity(doctor);
        entity.setId(id);
        try {
            return doctorDao.update(entity)
                    .map(doctorMapper::toDto)
                    .orElseThrow(() -> new DoctorNotFoundException(id));
        } catch (DuplicateKeyException ex) {
            throw new EmailConflictException(doctor.email());
        }
    }

    @Override
    @CacheEvict(cacheNames = CacheConfig.DOCTORS_CACHE, key = "#id")
    public void delete(Long id) {
        if (!doctorDao.delete(id)) {
            throw new DoctorNotFoundException(id);
        }
        log.info("Deleted doctor {}", id);
    }
}
