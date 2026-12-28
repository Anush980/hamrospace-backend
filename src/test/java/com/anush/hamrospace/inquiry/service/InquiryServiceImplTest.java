package com.anush.hamrospace.inquiry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.inquiry.dto.request.InquiryCreateRequest;
import com.anush.hamrospace.inquiry.dto.request.InquiryDecisionRequest;
import com.anush.hamrospace.inquiry.dto.response.InquiryResponse;
import com.anush.hamrospace.inquiry.entity.ListingInquiry;
import com.anush.hamrospace.inquiry.enums.InquiryStatus;
import com.anush.hamrospace.inquiry.mapper.InquiryMapper;
import com.anush.hamrospace.inquiry.repository.ListingInquiryRepository;
import com.anush.hamrospace.inquiry.service.impl.InquiryServiceImpl;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class InquiryServiceImplTest {

    private static final UUID LISTING_ID = UUID.randomUUID();
    private static final UUID HOST_ID = UUID.randomUUID();
    private static final UUID INQUIRER_ID = UUID.randomUUID();
    private static final UUID OTHER_ID = UUID.randomUUID();
    private static final UUID INQUIRY_ID = UUID.randomUUID();

    @Mock
    private ListingInquiryRepository inquiryRepository;
    @Mock
    private ListingRepository listingRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private InquiryMapper inquiryMapper;

    @InjectMocks
    private InquiryServiceImpl service;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createInquiryRejectsNonInquiryListing() {
        authenticate(INQUIRER_ID);
        when(userRepository.findById(INQUIRER_ID)).thenReturn(Optional.of(user(INQUIRER_ID)));
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID))
                .thenReturn(Optional.of(listing(BookingMode.DIRECT)));

        assertThatThrownBy(() -> service.createInquiry(
                new InquiryCreateRequest(LISTING_ID, "Interested", null)))
                .isInstanceOf(BadRequestException.class);
        verify(inquiryRepository, never()).save(any());
    }

    @Test
    void hostCanAcceptPendingInquiry() {
        authenticate(HOST_ID);
        ListingInquiry inquiry = inquiry(InquiryStatus.PENDING);
        when(inquiryRepository.findByIdAndDeletedAtIsNull(INQUIRY_ID)).thenReturn(Optional.of(inquiry));
        when(inquiryRepository.save(any(ListingInquiry.class))).thenAnswer(inv -> inv.getArgument(0));
        when(inquiryMapper.toResponse(any(ListingInquiry.class))).thenReturn(mockResponse());

        InquiryResponse response = service.acceptInquiry(INQUIRY_ID, new InquiryDecisionRequest("Call me"));

        assertThat(response).isNotNull();
        ArgumentCaptor<ListingInquiry> captor = ArgumentCaptor.forClass(ListingInquiry.class);
        verify(inquiryRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(InquiryStatus.ACCEPTED);
        assertThat(captor.getValue().getHostNote()).isEqualTo("Call me");
    }

    @Test
    void nonHostCannotAcceptInquiry() {
        authenticate(OTHER_ID);
        when(inquiryRepository.findByIdAndDeletedAtIsNull(INQUIRY_ID))
                .thenReturn(Optional.of(inquiry(InquiryStatus.PENDING)));

        assertThatThrownBy(() -> service.acceptInquiry(INQUIRY_ID, null))
                .isInstanceOf(AccessDeniedException.class);
        verify(inquiryRepository, never()).save(any());
    }

    @Test
    void inquirerCanCancelOwnPendingInquiry() {
        authenticate(INQUIRER_ID);
        when(inquiryRepository.findByIdAndDeletedAtIsNull(INQUIRY_ID))
                .thenReturn(Optional.of(inquiry(InquiryStatus.PENDING)));
        when(inquiryRepository.save(any(ListingInquiry.class))).thenAnswer(inv -> inv.getArgument(0));
        when(inquiryMapper.toResponse(any(ListingInquiry.class))).thenReturn(mockResponse());

        service.cancelInquiry(INQUIRY_ID);

        ArgumentCaptor<ListingInquiry> captor = ArgumentCaptor.forClass(ListingInquiry.class);
        verify(inquiryRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(InquiryStatus.CANCELLED);
    }

    private static ListingInquiry inquiry(InquiryStatus status) {
        ListingInquiry inquiry = new ListingInquiry();
        inquiry.setId(INQUIRY_ID);
        inquiry.setListing(listing(BookingMode.INQUIRY));
        inquiry.setInquirer(user(INQUIRER_ID));
        inquiry.setStatus(status);
        return inquiry;
    }

    private static Listing listing(BookingMode mode) {
        Listing listing = new Listing();
        listing.setId(LISTING_ID);
        listing.setHost(user(HOST_ID));
        listing.setBookingMode(mode);
        listing.setActive(true);
        listing.setAvailable(true);
        return listing;
    }

    private static User user(UUID id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    private static InquiryResponse mockResponse() {
        return org.mockito.Mockito.mock(InquiryResponse.class);
    }

    private static void authenticate(UUID userId) {
        UserPrincipal principal = new UserPrincipal(
                userId, userId + "@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
