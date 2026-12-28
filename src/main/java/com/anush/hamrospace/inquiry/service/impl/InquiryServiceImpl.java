package com.anush.hamrospace.inquiry.service.impl;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.inquiry.dto.request.InquiryCreateRequest;
import com.anush.hamrospace.inquiry.dto.request.InquiryDecisionRequest;
import com.anush.hamrospace.inquiry.dto.response.InquiryResponse;
import com.anush.hamrospace.inquiry.entity.ListingInquiry;
import com.anush.hamrospace.inquiry.enums.InquiryStatus;
import com.anush.hamrospace.inquiry.mapper.InquiryMapper;
import com.anush.hamrospace.inquiry.repository.ListingInquiryRepository;
import com.anush.hamrospace.inquiry.service.InquiryService;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class InquiryServiceImpl implements InquiryService {

    private final ListingInquiryRepository inquiryRepository;
    private final ListingRepository listingRepository;
    private final UserRepository userRepository;
    private final InquiryMapper inquiryMapper;

    @Override
    public InquiryResponse createInquiry(InquiryCreateRequest request) {
        UUID inquirerId = SecurityUtil.getCurrentUserId();
        User inquirer = userRepository.findById(inquirerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Listing listing = listingRepository.findByIdAndDeletedAtIsNull(request.listingId())
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (listing.getHost() != null && inquirerId.equals(listing.getHost().getId())) {
            throw new BadRequestException("You cannot send an inquiry to your own listing");
        }
        if (listing.getBookingMode() != BookingMode.INQUIRY) {
            throw new BadRequestException("This listing does not accept inquiries");
        }
        if (!listing.isActive() || !listing.isAvailable()) {
            throw new ConflictException("Listing is not available for inquiries");
        }
        if (inquiryRepository.existsByListingIdAndInquirerIdAndStatusAndDeletedAtIsNull(
                listing.getId(), inquirerId, InquiryStatus.PENDING)) {
            throw new ConflictException("You already have a pending inquiry for this listing");
        }

        ListingInquiry inquiry = new ListingInquiry();
        inquiry.setListing(listing);
        inquiry.setInquirer(inquirer);
        inquiry.setMessage(request.message() == null || request.message().isBlank() ? null : request.message().trim());
        inquiry.setVisitRequestedAt(request.visitRequestedAt());
        inquiry.setStatus(InquiryStatus.PENDING);

        return inquiryMapper.toResponse(inquiryRepository.save(inquiry));
    }

    @Override
    @Transactional(readOnly = true)
    public List<InquiryResponse> getMyInquiries() {
        UUID userId = SecurityUtil.getCurrentUserId();
        return inquiryRepository.findByInquirerIdAndDeletedAtIsNullOrderByCreatedAtDesc(userId).stream()
                .map(inquiryMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<InquiryResponse> getHostRequests() {
        UUID userId = SecurityUtil.getCurrentUserId();
        return inquiryRepository.findByListingHostIdAndDeletedAtIsNullOrderByCreatedAtDesc(userId).stream()
                .map(inquiryMapper::toResponse)
                .toList();
    }

    @Override
    public InquiryResponse acceptInquiry(UUID inquiryId, InquiryDecisionRequest request) {
        ListingInquiry inquiry = findForHost(inquiryId);
        requirePending(inquiry);
        inquiry.setStatus(InquiryStatus.ACCEPTED);
        inquiry.setHostNote(normalizeNote(request));
        return inquiryMapper.toResponse(inquiryRepository.save(inquiry));
    }

    @Override
    public InquiryResponse rejectInquiry(UUID inquiryId, InquiryDecisionRequest request) {
        ListingInquiry inquiry = findForHost(inquiryId);
        requirePending(inquiry);
        inquiry.setStatus(InquiryStatus.REJECTED);
        inquiry.setHostNote(normalizeNote(request));
        return inquiryMapper.toResponse(inquiryRepository.save(inquiry));
    }

    @Override
    public InquiryResponse cancelInquiry(UUID inquiryId) {
        UUID userId = SecurityUtil.getCurrentUserId();
        ListingInquiry inquiry = findInquiry(inquiryId);
        if (inquiry.getInquirer() == null || !userId.equals(inquiry.getInquirer().getId())) {
            throw new AccessDeniedException("Only the inquirer can cancel this inquiry");
        }
        if (inquiry.getStatus() != InquiryStatus.PENDING) {
            throw new ConflictException("Only pending inquiries can be cancelled");
        }
        inquiry.setStatus(InquiryStatus.CANCELLED);
        return inquiryMapper.toResponse(inquiryRepository.save(inquiry));
    }

    private ListingInquiry findForHost(UUID inquiryId) {
        UUID userId = SecurityUtil.getCurrentUserId();
        ListingInquiry inquiry = findInquiry(inquiryId);
        if (inquiry.getListing() == null || inquiry.getListing().getHost() == null
                || !userId.equals(inquiry.getListing().getHost().getId())) {
            throw new AccessDeniedException("Only the listing host can respond to this inquiry");
        }
        return inquiry;
    }

    private ListingInquiry findInquiry(UUID inquiryId) {
        return inquiryRepository.findByIdAndDeletedAtIsNull(inquiryId)
                .orElseThrow(() -> new ResourceNotFoundException("Inquiry not found"));
    }

    private void requirePending(ListingInquiry inquiry) {
        if (inquiry.getStatus() != InquiryStatus.PENDING) {
            throw new ConflictException("Only pending inquiries can be accepted or rejected");
        }
    }

    private String normalizeNote(InquiryDecisionRequest request) {
        if (request == null || request.hostNote() == null || request.hostNote().isBlank()) {
            return null;
        }
        return request.hostNote().trim();
    }
}
