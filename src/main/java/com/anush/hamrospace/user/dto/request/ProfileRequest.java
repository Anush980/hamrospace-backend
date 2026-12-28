package com.anush.hamrospace.user.dto.request;

import com.anush.hamrospace.user.enums.AddressType;
import com.anush.hamrospace.user.enums.PreferredLanguage;
import com.anush.hamrospace.user.enums.UiTheme;

import jakarta.validation.constraints.Size;


public record ProfileRequest(

        @Size(max = 255, message = "Full name must be at most 255 characters")
        String fullName,

        String phoneNumber,

        String whatsappNumber,

        String payoutKhaltiNumber,

        String payoutAccountDetails,

        AddressType addressType,

        String address,

        String profileImageUrl,

        String bio,

        PreferredLanguage preferredLanguage,

        UiTheme uiTheme
    ) {

}
