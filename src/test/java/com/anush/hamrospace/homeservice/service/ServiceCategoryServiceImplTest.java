package com.anush.hamrospace.homeservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.anush.hamrospace.core.exception.base.AppException;
import com.anush.hamrospace.homeservice.dto.request.ServiceCategoryRequest;
import com.anush.hamrospace.homeservice.entity.ServiceCategory;
import com.anush.hamrospace.homeservice.repository.HomeServiceRepository;
import com.anush.hamrospace.homeservice.repository.ServiceCategoryRepository;
import com.anush.hamrospace.homeservice.service.impl.ServiceCategoryServiceImpl;

@ExtendWith(MockitoExtension.class)
class ServiceCategoryServiceImplTest {

    @Mock
    private ServiceCategoryRepository repository;
    @Mock
    private HomeServiceRepository homeServiceRepository;

    @InjectMocks
    private ServiceCategoryServiceImpl service;

    @Test
    void createRejectsNameOfSoftDeletedCategoryWithConflict() {
        ServiceCategory deleted = new ServiceCategory();
        deleted.setId(UUID.randomUUID());
        deleted.setName("Plumbing");
        deleted.softDelete();
        when(repository.findByNameIgnoreCase("Plumbing")).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> service.create(new ServiceCategoryRequest("Plumbing", null, null, true)))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(appException.getMessage()).contains("already exists");
                });
        verify(repository, never()).save(any());
    }

    @Test
    void deleteIsBlockedWhenCategoryHasProviders() {
        UUID categoryId = UUID.randomUUID();
        ServiceCategory category = new ServiceCategory();
        category.setId(categoryId);
        category.setName("Plumbing");
        when(repository.findByIdAndDeletedAtIsNull(categoryId)).thenReturn(Optional.of(category));
        when(homeServiceRepository.existsByCategoryIdAndDeletedAtIsNull(categoryId)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(categoryId))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(appException.getMessage()).contains("service providers");
                });
        verify(repository, never()).save(any());
    }
}
