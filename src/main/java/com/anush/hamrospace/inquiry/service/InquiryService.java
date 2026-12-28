package com.anush.hamrospace.inquiry.service;

import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.inquiry.dto.request.InquiryCreateRequest;
import com.anush.hamrospace.inquiry.dto.request.InquiryDecisionRequest;
import com.anush.hamrospace.inquiry.dto.response.InquiryResponse;

public interface InquiryService {

    InquiryResponse createInquiry(InquiryCreateRequest request);

    List<InquiryResponse> getMyInquiries();

    List<InquiryResponse> getHostRequests();

    InquiryResponse acceptInquiry(UUID inquiryId, InquiryDecisionRequest request);

    InquiryResponse rejectInquiry(UUID inquiryId, InquiryDecisionRequest request);

    InquiryResponse cancelInquiry(UUID inquiryId);
}
