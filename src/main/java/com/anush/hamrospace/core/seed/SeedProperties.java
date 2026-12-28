package com.anush.hamrospace.core.seed;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.SpecInputType;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.seed")
public class SeedProperties {

    /** Base (prod) seeding: admin + reference metadata. */
    private Base base = new Base();

    /** Dev seeding: reference metadata + demo users/listings/home services (requires dev profile). */
    private Dev dev = new Dev();

    /** When true, existing seeded rows may be updated to match YAML. Default false. */
    private boolean overwrite = false;

    private Admin admin = new Admin();
    private List<AmenitySeed> amenities = new ArrayList<>();
    private List<ListingTypeSeed> listingTypes = new ArrayList<>();
    private List<SpecSeed> specifications = new ArrayList<>();
    private List<TypeSpecLinkSeed> typeSpecLinks = new ArrayList<>();
    private List<TypeAmenityLinkSeed> typeAmenityLinks = new ArrayList<>();

    @Getter
    @Setter
    public static class Base {
        private boolean enabled = false;
    }

    @Getter
    @Setter
    public static class Dev {
        private boolean enabled = false;
    }

    @Getter
    @Setter
    public static class Admin {
        private String email;
        private String password;
        private String name = "HamroSpace Admin";
        private String phone;
    }

    @Getter
    @Setter
    public static class AmenitySeed {
        private String name;
        private String description;
        private String category;
        private boolean featured = false;
    }

    @Getter
    @Setter
    public static class ListingTypeSeed {
        private String code;
        private String name;
        private String icon;
        private List<ListingPurpose> allowedPurposes = new ArrayList<>();
        private boolean active = true;
    }

    @Getter
    @Setter
    public static class SpecSeed {
        private String code;
        private String name;
        private String icon;
        private SpecInputType inputType;
        private String unit;
        private List<String> options = new ArrayList<>();
        private boolean active = true;
    }

    @Getter
    @Setter
    public static class TypeSpecLinkSeed {
        private String listingTypeCode;
        private String specCode;
        private boolean required = false;
        private boolean highlight = false;
        private int displayOrder = 0;
    }

    @Getter
    @Setter
    public static class TypeAmenityLinkSeed {
        private String listingTypeCode;
        private String amenityName;
        private int displayOrder = 0;
    }
}
