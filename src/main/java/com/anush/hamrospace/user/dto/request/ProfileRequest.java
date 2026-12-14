package com.anush.hamrospace.user.dto.request;

import com.anush.hamrospace.user.enums.AddressType;
import com.anush.hamrospace.user.enums.PreferredLanguage;
import com.anush.hamrospace.user.enums.UiTheme;


public record ProfileRequest(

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
