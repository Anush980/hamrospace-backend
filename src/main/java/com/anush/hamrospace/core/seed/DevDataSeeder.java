package com.anush.hamrospace.core.seed;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import com.anush.hamrospace.amenity.entity.Amenity;
import com.anush.hamrospace.amenity.enums.AmenityCategory;
import com.anush.hamrospace.amenity.repository.AmenityRepository;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingImage;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.enums.PropertyType;
import com.anush.hamrospace.listing.enums.RoomType;
import com.anush.hamrospace.common.enums.SubmissionSource;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.util.SpatialUtils;
import com.anush.hamrospace.user.entity.Profile;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.AddressType;
import com.anush.hamrospace.user.enums.PreferredLanguage;
import com.anush.hamrospace.user.enums.SubscriptionType;
import com.anush.hamrospace.user.enums.UiTheme;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@org.springframework.context.annotation.Profile("dev")
@RequiredArgsConstructor
public class DevDataSeeder implements CommandLineRunner {

    private static final String SEED_MARKER_EMAIL = "admin@hamrospace.dev";
    private static final String DEFAULT_PASSWORD = "Password@123";

    private final UserRepository userRepository;
    private final AmenityRepository amenityRepository;
    private final ListingRepository listingRepository;
    private final PasswordEncoder passwordEncoder;
    private final SpatialUtils spatialUtils;

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.existsByEmail(SEED_MARKER_EMAIL)) {
            log.info("Dev seed data already present, skipping base seed.");
            seedKtmData();
            return;
        }

        log.info("Seeding dev data...");
        List<Amenity> amenities = seedAmenities();
        User admin = seedAdmin();
        User hostOne = seedUser("Ramesh Karki", "ramesh@hamrospace.dev", "+977-9800000001",
                "Local host in Biratnagar with clean and affordable rooms.", AddressType.HOME,
                "Main Road, Biratnagar-10, Morang");
        User hostTwo = seedUser("Sita Gurung", "sita@hamrospace.dev", "+977-9800000002",
                "Property owner offering family-friendly flats and apartments.", AddressType.WORK,
                "Traffic Chowk, Biratnagar-05, Morang");

        seedListingsForHost(hostOne, hostOneTemplates(), amenities, 0);
        seedListingsForHost(hostTwo, hostTwoTemplates(), amenities, 100);
        seedKtmData();

        log.info("Dev seed complete: admin={}, users=2, listings={}, amenities={}",
                admin.getEmail(), listingRepository.count(), amenityRepository.count());
    }

    private void seedKtmData() {
        final String ktmHostEmail = "ktm-host@hamrospace.dev";
        if (userRepository.existsByEmail(ktmHostEmail)) {
            return;
        }
        List<Amenity> amenities = amenityRepository.findAll();
        if (amenities.isEmpty()) {
            amenities = seedAmenities();
        }
        User ktmHost = seedUser("Prakash Shrestha", ktmHostEmail, "+977-9841000101",
                "Verified host offering rooms and flats across Kathmandu Valley.", AddressType.HOME,
                "New Baneshwor, Kathmandu-10");

        record KtmSeed(String title, String area, String address, double lat, double lng,
                long rent, long deposit, PropertyType prop, RoomType room,
                BookingMode mode, boolean negotiable, String img) {}

        List<KtmSeed> items = List.of(
                new KtmSeed("Sunny Single Room in New Baneshwor", "New Baneshwor, Kathmandu",
                        "Sangam Chowk, New Baneshwor, Kathmandu", 27.6947, 85.3390,
                        11500, 11500, PropertyType.ROOM, RoomType.PRIVATE_ROOM, BookingMode.DIRECT, true,
                        "https://images.unsplash.com/photo-1522708323590-d24dbb6b0267?auto=format&fit=crop&w=1000&q=80"),
                new KtmSeed("Modern 1BHK Flat near Jhamsikhel", "Jhamsikhel, Lalitpur",
                        "Jhamsikhel Road, Lalitpur-03", 27.6788, 85.3082,
                        24000, 24000, PropertyType.FLAT, RoomType.ENTIRE_PLACE, BookingMode.REQUEST, true,
                        "https://images.unsplash.com/photo-1502672260266-1c1ef2d93688?auto=format&fit=crop&w=1000&q=80"),
                new KtmSeed("Cozy Private Room in Koteshwor", "Koteshwor, Kathmandu",
                        "Koteshwor Chowk, Kathmandu-32", 27.6792, 85.3497,
                        14500, 14500, PropertyType.ROOM, RoomType.PRIVATE_ROOM, BookingMode.DIRECT, false,
                        "https://images.unsplash.com/photo-1560448204-e02f11c3d0e2?auto=format&fit=crop&w=1000&q=80"),
                new KtmSeed("Shared Student Room in Chabahil", "Chabahil, Kathmandu",
                        "Mitrapark, Chabahil, Kathmandu-07", 27.7172, 85.3467,
                        8500, 5000, PropertyType.ROOM, RoomType.SHARED_ROOM, BookingMode.REQUEST, true,
                        "https://images.unsplash.com/photo-1555854877-bab0e564b8d5?auto=format&fit=crop&w=1000&q=80"),
                new KtmSeed("Spacious 2BHK Apartment in Maharajgunj", "Maharajgunj, Kathmandu",
                        "Teaching Hospital Road, Maharajgunj, Kathmandu", 27.7361, 85.3300,
                        32000, 32000, PropertyType.APARTMENT, RoomType.ENTIRE_PLACE, BookingMode.REQUEST, true,
                        "https://images.unsplash.com/photo-1493809842364-78817add7ffb?auto=format&fit=crop&w=1000&q=80"),
                new KtmSeed("Quiet Private Room in Patan", "Patan, Lalitpur",
                        "Mangal Bazar, Patan, Lalitpur", 27.6727, 85.3253,
                        10500, 10500, PropertyType.ROOM, RoomType.PRIVATE_ROOM, BookingMode.DIRECT, false,
                        "https://images.unsplash.com/photo-1505693416388-ac5ce068fe85?auto=format&fit=crop&w=1000&q=80")
        );

        int idx = 200;
        for (KtmSeed k : items) {
            Listing listing = new Listing();
            listing.setHost(ktmHost);
            listing.setTitle(k.title());
            listing.setSlug(slugify(k.title()) + "-" + idx);
            listing.setDescription(k.title() + " with 24/7 water supply, high-speed Wi-Fi, and easy access to public transport.");
            listing.setTagline("Verified Kathmandu Valley stay");
            listing.setHouseRules(new ArrayList<>(List.of("No loud music after 10 PM", "Keep common areas clean")));
            listing.setRent(BigDecimal.valueOf(k.rent()));
            listing.setDeposit(BigDecimal.valueOf(k.deposit()));
            listing.setAddress(k.address());
            listing.setArea(k.area());
            listing.setCoordinates(spatialUtils.createPoint(k.lat(), k.lng()));
            listing.setStatus(ListingStatus.ACTIVE);
            listing.setPricingType(PricingType.PER_MONTH);
            listing.setBookingMode(k.mode());
            listing.setNegotiable(k.negotiable());
            listing.setSubmissionSource(SubmissionSource.HOST_DIRECT);
            listing.setName("Prakash Shrestha");
            listing.setPhoneNumber("+977-9841000101");
            listing.setWhatsappNumber("+977-9841000101");
            listing.setVerified(true);
            listing.setMaxGuests(2);
            listing.setBedrooms(1);
            listing.setBeds(1);
            listing.setBathrooms(1.0);
            listing.setPropertyType(k.prop());
            listing.setRoomType(k.room());
            listing.setAvailableFrom(Instant.now().minus(5, ChronoUnit.DAYS));
            listing.setMinStayMonths(1);
            listing.setAvailable(true);
            listing.setActive(true);
            listing.setAmenities(pickAmenities(amenities, List.of("Wi-Fi", "24/7 Water")));
            addImage(listing, k.img(), k.title(), 0);
            listingRepository.save(listing);
            idx++;
        }
        log.info("Seeded {} Kathmandu Valley listings.", items.size());
    }

    private User seedAdmin() {
        User user = baseUser("admin@hamrospace.dev", UserRole.ADMIN, SubscriptionType.PAID);
        user.setEmailVerified(true);
        user.setEmailVerifiedAt(Instant.now().minus(30, ChronoUnit.DAYS));
        user.setTermsAcceptedAt(Instant.now().minus(30, ChronoUnit.DAYS));

        Profile profile = new Profile();
        profile.setFullName("HamroSpace Admin");
        profile.setPhoneNumber("+977-9800000000");
        profile.setAddress("Biratnagar, Morang, Nepal");
        profile.setBio("Platform administrator account for local development.");
        profile.setPreferredLanguage(PreferredLanguage.ENGLISH);
        profile.setUiTheme(UiTheme.SYSTEM);
        profile.setProfileImageUrl("https://images.unsplash.com/photo-1472099645785-5658abf4ff4e?w=256&h=256&fit=crop&crop=face");
        user.setProfile(profile);

        return userRepository.save(user);
    }

    private User seedUser(String fullName, String email, String phone, String bio,
            AddressType addressType, String address) {
        User user = baseUser(email, UserRole.USER, SubscriptionType.FREE);
        user.setEmailVerified(true);
        user.setEmailVerifiedAt(Instant.now().minus(15, ChronoUnit.DAYS));
        user.setTermsAcceptedAt(Instant.now().minus(15, ChronoUnit.DAYS));

        Profile profile = new Profile();
        profile.setFullName(fullName);
        profile.setPhoneNumber(phone);
        profile.setAddress(address);
        profile.setBio(bio);
        profile.setPreferredLanguage(PreferredLanguage.ENGLISH);
        profile.setUiTheme(UiTheme.LIGHT);
        profile.setProfileImageUrl(seedAvatarUrl(fullName));
        user.setProfile(profile);

        return userRepository.save(user);
    }

    private User baseUser(String email, UserRole role, SubscriptionType subscriptionType) {
        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setSubscriptionType(subscriptionType);
        return user;
    }

    private List<Amenity> seedAmenities() {
        List<AmenitySeed> seeds = List.of(
                new AmenitySeed("WiFi", "High-speed internet", AmenityCategory.UTILITY, true),
                new AmenitySeed("24/7 Water", "Reliable water supply", AmenityCategory.UTILITY, true),
                new AmenitySeed("Electricity Backup", "Inverter or backup power", AmenityCategory.UTILITY, false),
                new AmenitySeed("Hot Water", "Geyser or solar hot water", AmenityCategory.COMFORT, true),
                new AmenitySeed("Air Conditioning", "AC cooling", AmenityCategory.COMFORT, false),
                new AmenitySeed("Furnished", "Basic furniture included", AmenityCategory.COMFORT, true),
                new AmenitySeed("Kitchen", "Kitchen access or private kitchen", AmenityCategory.COMFORT, true),
                new AmenitySeed("Parking", "Bike or car parking", AmenityCategory.CONVENIENCE, true),
                new AmenitySeed("Laundry", "Laundry/washing area", AmenityCategory.CONVENIENCE, false),
                new AmenitySeed("Pet Friendly", "Pets allowed", AmenityCategory.CONVENIENCE, false),
                new AmenitySeed("CCTV", "Security camera coverage", AmenityCategory.SAFETY, true),
                new AmenitySeed("Security Guard", "On-site security", AmenityCategory.SAFETY, false),
                new AmenitySeed("Fire Extinguisher", "Fire safety equipment", AmenityCategory.SAFETY, false),
                new AmenitySeed("Balcony", "Private or shared balcony", AmenityCategory.COMFORT, false)
        );

        List<Amenity> result = new ArrayList<>();
        for (AmenitySeed seed : seeds) {
            Amenity amenity = amenityRepository.findByActiveTrue().stream()
                    .filter(a -> a.getName().equalsIgnoreCase(seed.name()))
                    .findFirst()
                    .orElseGet(() -> {
                        Amenity a = new Amenity();
                        a.setName(seed.name());
                        a.setDescription(seed.description());
                        a.setCategory(seed.category());
                        a.setFeatured(seed.featured());
                        a.setActive(true);
                        return amenityRepository.save(a);
                    });
            result.add(amenity);
        }
        return result;
    }

    private void seedListingsForHost(User host, List<ListingSeed> templates, List<Amenity> amenities, int slugOffset) {
        int index = 0;
        for (ListingSeed template : templates) {
            Listing listing = new Listing();
            listing.setHost(host);
            listing.setTitle(template.title());
            listing.setSlug(slugify(template.title()) + "-" + (slugOffset + index + 1));
            listing.setDescription(template.description());
            listing.setTagline(template.tagline());
            listing.setHouseRules(new ArrayList<>(template.houseRules()));
            listing.setRent(BigDecimal.valueOf(template.rent()));
            listing.setDeposit(template.deposit() == null ? null : BigDecimal.valueOf(template.deposit()));
            listing.setAddress(template.address());
            listing.setCoordinates(spatialUtils.createPoint(template.latitude(), template.longitude()));
            listing.setStatus(template.status());
            listing.setRejectionReason(template.rejectionReason());
            listing.setPricingType(template.pricingType());
            listing.setBookingMode(BookingMode.DIRECT);
            listing.setSubmissionSource(SubmissionSource.HOST_DIRECT);
            listing.setName(host.getProfile() != null && host.getProfile().getFullName() != null
                    ? host.getProfile().getFullName() : host.getEmail());
            listing.setPhoneNumber(host.getProfile() != null && host.getProfile().getPhoneNumber() != null
                    ? host.getProfile().getPhoneNumber() : "+977-9800000000");
            listing.setWhatsappNumber(host.getProfile() != null ? host.getProfile().getPhoneNumber() : null);
            listing.setVerified(template.verified());
            listing.setMaxGuests(template.maxGuests());
            listing.setBedrooms(template.bedrooms());
            listing.setBeds(template.beds());
            listing.setBathrooms(template.bathrooms());
            listing.setAreaSqFt(template.areaSqFt());
            listing.setPropertyType(template.propertyType());
            listing.setRoomType(template.roomType());
            listing.setAvailableFrom(Instant.now().minus(template.availableFromDaysAgo(), ChronoUnit.DAYS));
            listing.setMinStayMonths(template.minStayMonths());
            listing.setAvailable(template.available());
            listing.setActive(template.active());
            listing.setAverageRating(BigDecimal.valueOf(template.averageRating()));
            listing.setReviewCount(template.reviewCount());
            listing.setAmenities(pickAmenities(amenities, template.amenityNames()));

            addImage(listing, template.imageUrl(), template.title(), 0);
            addImage(listing, template.secondaryImageUrl(), template.title() + " interior", 1);

            listingRepository.save(listing);
            index++;
        }
    }

    private void addImage(Listing listing, String url, String altText, int order) {
        if (url == null || url.isBlank()) {
            return;
        }
        ListingImage image = new ListingImage();
        image.setObjectKey(url); // absolute URL supported by S3StorageServiceImpl.getFullUrl
        image.setAltText(altText);
        image.setDisplayOrder(order);
        listing.addImage(image);
    }

    private Set<Amenity> pickAmenities(List<Amenity> amenities, List<String> names) {
        Set<Amenity> selected = new HashSet<>();
        for (String name : names) {
            for (Amenity amenity : amenities) {
                if (amenity.getName().equalsIgnoreCase(name)) {
                    selected.add(amenity);
                }
            }
        }
        return selected;
    }

    private String slugify(String title) {
        String base = title == null ? "listing" : title.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("-+", "-")
                .replaceAll("^-|-$", "");
        return base.isBlank() ? "listing" : base;
    }

    private String seedAvatarUrl(String fullName) {
        // deterministic avatar style using pravatar index from name hash
        int idx = Math.floorMod(fullName.hashCode(), 70) + 1;
        return "https://i.pravatar.cc/256?img=" + idx;
    }

    private List<ListingSeed> hostOneTemplates() {
        return List.of(
                listing("Cozy Private Room near Main Road", "Quiet room with fast WiFi and easy transport access",
                        "A clean private room close to Main Road, ideal for students and working professionals. Includes basic furniture, good ventilation, and quick access to local shops.",
                        6500, 6500, "Main Road, Biratnagar-10, Morang", "Biratnagar-10", 26.4525, 87.2718,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 1, 1, 1, 1.0, 180,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 7, 1, true, true, 4.6, 12,
                        List.of("WiFi", "24/7 Water", "Furnished", "Parking", "CCTV"),
                        List.of("No smoking inside", "Keep common areas clean"),
                        "https://images.unsplash.com/photo-1522771739844-6a9f6d5f14af?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1505693416388-ac5ce068fe85?w=900&h=600&fit=crop"),
                listing("Affordable Student Room at College Road", "Budget-friendly room near colleges",
                        "Simple and affordable room for students. Walking distance to local colleges, stationery shops, and eateries. Water and WiFi included.",
                        5000, 3000, "College Road, Biratnagar-07, Morang", "Biratnagar-07", 26.4589, 87.2861,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 1, 1, 1, 1.0, 140,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 3, 1, true, true, 4.2, 5,
                        List.of("WiFi", "24/7 Water", "Furnished"),
                        List.of("Students preferred", "No loud music after 10 PM"),
                        "https://images.unsplash.com/photo-1513694203232-719a280e022f?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1493663284031-b7e3aefcae8e?w=900&h=600&fit=crop"),
                listing("Shared Room for Workers", "Low-cost shared stay near industrial area",
                        "Shared room with separate beds, good ventilation, and easy access to the industrial area. Suitable for workers looking for affordable monthly stay.",
                        3500, 2000, "Tankisinwari Road, Biratnagar-13, Morang", "Biratnagar-13", 26.4451, 87.2652,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 2, 1, 2, 1.0, 160,
                        PropertyType.ROOM, RoomType.SHARED_ROOM, 1, 1, true, true, 3.9, 3,
                        List.of("24/7 Water", "Parking"),
                        List.of("Respect roommates", "No alcohol inside room"),
                        "https://images.unsplash.com/photo-1554995207-c18c203602cb?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1595526114035-0d45ed16cfbf?w=900&h=600&fit=crop"),
                listing("1BHK Flat near Traffic Chowk", "Compact flat with kitchen and balcony",
                        "A neat 1BHK flat perfect for a small family or couple. Includes kitchen, balcony, and parking space. Located in a safe neighborhood.",
                        12000, 12000, "Traffic Chowk, Biratnagar-05, Morang", "Biratnagar-05", 26.4558, 87.2762,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 3, 1, 1, 1.0, 550,
                        PropertyType.FLAT, RoomType.ENTIRE_PLACE, 10, 3, true, true, 4.8, 21,
                        List.of("WiFi", "24/7 Water", "Kitchen", "Parking", "Balcony", "CCTV"),
                        List.of("Family preferred", "No parties"),
                        "https://images.unsplash.com/photo-1493809842364-78817add7ffb?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1484154218962-a197022b5858?w=900&h=600&fit=crop"),
                listing("Family House with Garden", "Spacious 2BHK house in peaceful area",
                        "Spacious family house with small garden, parking, and separate kitchen. Good for families wanting a calm residential area in Biratnagar.",
                        22000, 20000, "Pushpalal Chowk, Biratnagar-04, Morang", "Biratnagar-04", 26.4632, 87.2729,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 5, 2, 3, 2.0, 1200,
                        PropertyType.HOUSE, RoomType.ENTIRE_PLACE, 15, 6, true, true, 4.7, 9,
                        List.of("24/7 Water", "Parking", "Kitchen", "Balcony", "CCTV"),
                        List.of("No commercial use", "Maintain garden"),
                        "https://images.unsplash.com/photo-1568605114967-8130f3a36994?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1570129477492-45c003edd2be?w=900&h=600&fit=crop"),
                listing("Furnished Studio near Rani Area", "Modern studio for short or monthly stay",
                        "A furnished studio with attached bathroom and kitchenette. Great for remote workers or couples looking for a modern place.",
                        15000, 10000, "Rani, Biratnagar-03, Morang", "Biratnagar-03", 26.4715, 87.2794,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 2, 1, 1, 1.0, 350,
                        PropertyType.APARTMENT, RoomType.ENTIRE_PLACE, 5, 1, true, true, 4.5, 7,
                        List.of("WiFi", "Hot Water", "Furnished", "Kitchen", "Air Conditioning"),
                        List.of("No smoking", "No pets"),
                        "https://images.unsplash.com/photo-1502672260266-1c1ef2d93688?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1536376072261-38c75010e6c9?w=900&h=600&fit=crop"),
                listing("Budget Room near Bus Park", "Convenient stay close to transport",
                        "Budget room near Biratnagar Bus Park. Ideal for people who travel frequently. Basic furniture and shared water supply.",
                        4500, 2000, "Bus Park, Biratnagar-06, Morang", "Biratnagar-06", 26.4498, 87.2835,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 1, 1, 1, 1.0, 120,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 2, 1, true, true, 3.8, 4,
                        List.of("24/7 Water", "Furnished"),
                        List.of("Keep noise low"),
                        "https://images.unsplash.com/photo-1512917774080-9991f1c4c750?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1484101403633-562f891dc89a?w=900&h=600&fit=crop"),
                listing("Pending 2BHK Flat at Tintolia", "New listing awaiting verification",
                        "Newly listed 2BHK flat in Tintolia area. Spacious rooms, good sunlight, and nearby grocery stores. Currently under review.",
                        18000, 18000, "Tintolia, Biratnagar-09, Morang", "Biratnagar-09", 26.4472, 87.2681,
                        ListingStatus.PENDING, null, PricingType.PER_MONTH, false, 4, 2, 2, 2.0, 900,
                        PropertyType.FLAT, RoomType.ENTIRE_PLACE, 12, 6, true, true, 0.0, 0,
                        List.of("WiFi", "24/7 Water", "Parking", "Kitchen"),
                        List.of("Family only", "No smoking"),
                        "https://images.unsplash.com/photo-1560448204-e02f11c3d0e2?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1497366754035-f200968a6e72?w=900&h=600&fit=crop"),
                listing("Rented Room near Hatkhola", "Currently rented - not available",
                        "Comfortable private room in Hatkhola. Currently rented out but listed for record/history. Clean and safe neighborhood.",
                        7000, 7000, "Hatkhola, Biratnagar-02, Morang", "Biratnagar-02", 26.4601, 87.2902,
                        ListingStatus.RENTED, null, PricingType.PER_MONTH, true, 1, 1, 1, 1.0, 170,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 20, 1, false, true, 4.4, 6,
                        List.of("WiFi", "24/7 Water", "Furnished", "CCTV"),
                        List.of("No pets"),
                        "https://images.unsplash.com/photo-1505691938895-1758d7feb511?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1519710164239-da123dc03ef4?w=900&h=600&fit=crop"),
                listing("Rejected Listing - Incomplete Details", "Example rejected listing for testing",
                        "This listing was rejected due to incomplete details and unclear photos. Kept for realism in seeded data.",
                        9000, 5000, "Biratnagar-11, Morang", "Biratnagar-11", 26.4422, 87.2591,
                        ListingStatus.REJECTED, "Photos are unclear and address details are incomplete.", PricingType.PER_MONTH, false, 2, 1, 1, 1.0, 300,
                        PropertyType.FLAT, RoomType.ENTIRE_PLACE, 30, 1, false, false, 0.0, 0,
                        List.of("24/7 Water"),
                        List.of("No smoking"),
                        "https://images.unsplash.com/photo-1481277542470-605612bd2d61?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1455587734955-081b22074882?w=900&h=600&fit=crop"),
                listing("Premium Apartment in Kathmandu Lazimpat", "Fully furnished premium stay",
                        "Premium furnished apartment in Lazimpat with modern amenities, great for expats and professionals. Slightly higher rent but excellent location.",
                        45000, 45000, "Lazimpat, Kathmandu, Bagmati Province", "Lazimpat, Kathmandu", 27.7219, 85.3240,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 3, 2, 2, 2.0, 1100,
                        PropertyType.APARTMENT, RoomType.ENTIRE_PLACE, 5, 6, true, true, 4.9, 34,
                        List.of("WiFi", "Hot Water", "Furnished", "Kitchen", "Parking", "Air Conditioning", "CCTV"),
                        List.of("No parties", "No smoking inside"),
                        "https://images.unsplash.com/photo-1522708323590-d24dbb6b0267?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1505693314120-0d443867891c?w=900&h=600&fit=crop"),
                listing("Quiet Flat in Pokhara Lakeside", "Peaceful flat near Lakeside",
                        "Comfortable 1BHK flat near Pokhara Lakeside. Great view, calm neighborhood, and close to cafes and walking paths.",
                        20000, 15000, "Lakeside, Pokhara-06, Kaski", "Lakeside, Pokhara", 28.2096, 83.9856,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 3, 1, 2, 1.0, 700,
                        PropertyType.FLAT, RoomType.ENTIRE_PLACE, 8, 3, true, true, 4.6, 14,
                        List.of("WiFi", "24/7 Water", "Kitchen", "Balcony", "Furnished"),
                        List.of("No loud parties", "Respect neighbors"),
                        "https://images.unsplash.com/photo-1512915922686-57c11dde9b6b?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1464146072230-91cabc968266?w=900&h=600&fit=crop"),
                listing("Single Room in Dharan", "Clean single room near BP Koirala area",
                        "Single private room in Dharan, suitable for students or medical interns. Close to market and public transport.",
                        7500, 5000, "Dharan-18, Sunsari", "Dharan-18", 26.8065, 87.2846,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 1, 1, 1, 1.0, 150,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 4, 1, true, true, 4.1, 6,
                        List.of("WiFi", "24/7 Water", "Furnished"),
                        List.of("No smoking"),
                        "https://images.unsplash.com/photo-1522771739844-6a9f6d5f14af?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1536376072261-38c75010e6c9?w=900&h=600&fit=crop"),
                listing("Commercial Shutter in Biratnagar", "Road-facing shutter for business",
                        "Road-facing shutter suitable for retail shop, office, or service business. Located in a busy market area with good foot traffic.",
                        28000, 50000, "Mahendra Chowk, Biratnagar-06, Morang", "Biratnagar-06", 26.4540, 87.2799,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 0, 0, 0, 1.0, 450,
                        PropertyType.SHUTTER, RoomType.ENTIRE_PLACE, 2, 12, true, true, 4.3, 8,
                        List.of("Electricity Backup", "CCTV"),
                        List.of("Business use only", "No hazardous materials"),
                        "https://images.unsplash.com/photo-1497366216548-37526070297c?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1497366811353-6870744d04b2?w=900&h=600&fit=crop"),
                listing("Nightly Stay Apartment in Itahari", "Short stay apartment near highway",
                        "Fully furnished apartment available for nightly stays. Good for travelers and business visitors passing through Itahari.",
                        2500, 2000, "Itahari-04, Sunsari", "Itahari-04", 26.6646, 87.2718,
                        ListingStatus.ACTIVE, null, PricingType.PER_NIGHT, true, 2, 1, 1, 1.0, 400,
                        PropertyType.APARTMENT, RoomType.ENTIRE_PLACE, 0, 0, true, true, 4.5, 18,
                        List.of("WiFi", "Hot Water", "Furnished", "Air Conditioning", "Parking"),
                        List.of("No smoking", "Check-in after 1 PM"),
                        "https://images.unsplash.com/photo-1522708323590-d24dbb6b0267?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1505693416388-ac5ce068fe85?w=900&h=600&fit=crop"),
                listing("2BHK House in Biratnagar-12", "Family house with parking and CCTV",
                        "A well-maintained 2BHK house with parking space and CCTV. Suitable for families looking for a safe residential area.",
                        24000, 24000, "Biratnagar-12, Morang", "Biratnagar-12", 26.4399, 87.2745,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 5, 2, 3, 2.0, 1300,
                        PropertyType.HOUSE, RoomType.ENTIRE_PLACE, 10, 6, true, true, 4.7, 11,
                        List.of("24/7 Water", "Parking", "Kitchen", "CCTV", "Balcony"),
                        List.of("Family preferred", "No loud music"),
                        "https://images.unsplash.com/photo-1570129477492-45c003edd2be?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1568605114967-8130f3a36994?w=900&h=600&fit=crop"),
                listing("Simple Room near Rangeli Road", "Cheap room with basic amenities",
                        "Basic room for budget renters. Close to Rangeli Road and local market. Water supply is reliable.",
                        4000, 2000, "Rangeli Road, Biratnagar-15, Morang", "Biratnagar-15", 26.4355, 87.2890,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 1, 1, 1, 1.0, 130,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 1, 1, true, true, 3.5, 2,
                        List.of("24/7 Water"),
                        List.of("No smoking"),
                        "https://images.unsplash.com/photo-1513694203232-719a280e022f?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1493663284031-b7e3aefcae8e?w=900&h=600&fit=crop"),
                listing("Unavailable 1BHK in Biratnagar-08", "Temporarily unavailable for maintenance",
                        "Nice 1BHK currently under maintenance. Will be available soon. Kept active for visibility in best-match recommendations.",
                        11000, 11000, "Biratnagar-08, Morang", "Biratnagar-08", 26.4488, 87.2812,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 2, 1, 1, 1.0, 500,
                        PropertyType.FLAT, RoomType.ENTIRE_PLACE, 25, 3, false, true, 4.0, 5,
                        List.of("WiFi", "24/7 Water", "Kitchen", "Parking"),
                        List.of("No pets"),
                        "https://images.unsplash.com/photo-1493809842364-78817add7ffb?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1560448204-e02f11c3d0e2?w=900&h=600&fit=crop"),
                listing("Luxury House in Budhhanagar Kathmandu", "High-end house for premium tenants",
                        "Large luxury house with modern kitchen, parking, and security. Suitable for families or office guest house use.",
                        85000, 100000, "Budhanilkantha, Kathmandu", "Budhanilkantha, Kathmandu", 27.7654, 85.3653,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 8, 4, 5, 4.0, 3200,
                        PropertyType.HOUSE, RoomType.ENTIRE_PLACE, 14, 12, true, true, 4.9, 16,
                        List.of("WiFi", "Hot Water", "Furnished", "Kitchen", "Parking", "CCTV", "Security Guard", "Balcony"),
                        List.of("No parties", "Verified tenants only"),
                        "https://images.unsplash.com/photo-1512917774080-9991f1c4c750?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1568605114967-8130f3a36994?w=900&h=600&fit=crop"),
                listing("Room near Itahari Chowk", "Convenient room for commuters",
                        "Private room near Itahari Chowk with easy access to buses and market. Affordable and clean.",
                        6000, 4000, "Itahari Chowk, Itahari-02, Sunsari", "Itahari-02", 26.6650, 87.2750,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 1, 1, 1, 1.0, 160,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 6, 1, true, true, 4.0, 3,
                        List.of("WiFi", "24/7 Water", "Parking"),
                        List.of("No loud music"),
                        "https://images.unsplash.com/photo-1505691938895-1758d7feb511?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1512915922686-57c11dde9b6b?w=900&h=600&fit=crop")
        );
    }

    private List<ListingSeed> hostTwoTemplates() {
        return List.of(
                listing("Sunny 2BHK Flat in Biratnagar-03", "Bright flat with balcony and parking",
                        "Sunny 2BHK flat with good ventilation, balcony, and parking. Close to schools and hospitals in Biratnagar-03.",
                        17000, 17000, "Biratnagar-03, Morang", "Biratnagar-03", 26.4708, 87.2780,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 4, 2, 2, 2.0, 950,
                        PropertyType.FLAT, RoomType.ENTIRE_PLACE, 9, 6, true, true, 4.7, 13,
                        List.of("WiFi", "24/7 Water", "Parking", "Kitchen", "Balcony"),
                        List.of("Family preferred"),
                        "https://images.unsplash.com/photo-1560448204-e02f11c3d0e2?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1484154218962-a197022b5858?w=900&h=600&fit=crop"),
                listing("Modern Apartment near Jahada Road", "Stylish apartment for small families",
                        "Modern apartment with furnished living area, kitchen, and secure parking. Located near Jahada Road with easy city access.",
                        21000, 20000, "Jahada Road, Biratnagar-13, Morang", "Biratnagar-13", 26.4445, 87.2620,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 4, 2, 2, 2.0, 1000,
                        PropertyType.APARTMENT, RoomType.ENTIRE_PLACE, 11, 6, true, true, 4.8, 19,
                        List.of("WiFi", "Hot Water", "Furnished", "Parking", "CCTV", "Kitchen"),
                        List.of("No pets", "No smoking"),
                        "https://images.unsplash.com/photo-1502672260266-1c1ef2d93688?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1522708323590-d24dbb6b0267?w=900&h=600&fit=crop"),
                listing("Private Room near Biratnagar Eye Hospital", "Quiet room ideal for medical staff",
                        "Private room close to Biratnagar Eye Hospital. Quiet, clean, and suitable for medical staff or students.",
                        8000, 8000, "Rani Road, Biratnagar-03, Morang", "Biratnagar-03", 26.4723, 87.2805,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 1, 1, 1, 1.0, 170,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 4, 1, true, true, 4.5, 10,
                        List.of("WiFi", "24/7 Water", "Furnished", "Hot Water"),
                        List.of("Quiet hours after 10 PM"),
                        "https://images.unsplash.com/photo-1505693416388-ac5ce068fe85?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1513694203232-719a280e022f?w=900&h=600&fit=crop"),
                listing("Budget Shared Room in Biratnagar-06", "Affordable shared accommodation",
                        "Affordable shared room with two beds and shared bathroom. Good for students and entry-level workers.",
                        3200, 1500, "Biratnagar-06, Morang", "Biratnagar-06", 26.4510, 87.2840,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 2, 1, 2, 1.0, 150,
                        PropertyType.ROOM, RoomType.SHARED_ROOM, 2, 1, true, true, 3.7, 2,
                        List.of("24/7 Water"),
                        List.of("Keep room clean"),
                        "https://images.unsplash.com/photo-1554995207-c18c203602cb?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1595526114035-0d45ed16cfbf?w=900&h=600&fit=crop"),
                listing("3BHK Family House in Biratnagar-02", "Large house with garden and parking",
                        "Spacious 3BHK family house with parking, garden, and separate kitchen. Located in a peaceful residential neighborhood.",
                        32000, 30000, "Biratnagar-02, Morang", "Biratnagar-02", 26.4615, 87.2920,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 7, 3, 4, 3.0, 1800,
                        PropertyType.HOUSE, RoomType.ENTIRE_PLACE, 20, 12, true, true, 4.9, 15,
                        List.of("24/7 Water", "Parking", "Kitchen", "Balcony", "CCTV", "Pet Friendly"),
                        List.of("Family only", "No commercial activity"),
                        "https://images.unsplash.com/photo-1568605114967-8130f3a36994?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1570129477492-45c003edd2be?w=900&h=600&fit=crop"),
                listing("Office Shutter near Main Road", "Commercial space in busy area",
                        "Commercial shutter on Main Road, suitable for office or small shop. High visibility and easy access.",
                        35000, 60000, "Main Road, Biratnagar-10, Morang", "Biratnagar-10", 26.4530, 87.2705,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 0, 0, 0, 1.0, 500,
                        PropertyType.SHUTTER, RoomType.ENTIRE_PLACE, 5, 12, true, true, 4.4, 7,
                        List.of("Electricity Backup", "CCTV", "Parking"),
                        List.of("Business use only"),
                        "https://images.unsplash.com/photo-1497366216548-37526070297c?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1497366811353-6870744d04b2?w=900&h=600&fit=crop"),
                listing("Pending Studio in Biratnagar-04", "New studio pending review",
                        "Compact studio apartment near Pushpalal Chowk. Newly listed and waiting for admin verification.",
                        10000, 8000, "Pushpalal Chowk, Biratnagar-04, Morang", "Biratnagar-04", 26.4640, 87.2735,
                        ListingStatus.PENDING, null, PricingType.PER_MONTH, false, 2, 1, 1, 1.0, 320,
                        PropertyType.APARTMENT, RoomType.ENTIRE_PLACE, 7, 1, true, true, 0.0, 0,
                        List.of("WiFi", "24/7 Water", "Furnished"),
                        List.of("No smoking"),
                        "https://images.unsplash.com/photo-1502672260266-1c1ef2d93688?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1536376072261-38c75010e6c9?w=900&h=600&fit=crop"),
                listing("Rented 1BHK near Traffic Chowk", "Currently occupied flat",
                        "1BHK flat near Traffic Chowk, currently rented. Good location and well-maintained building.",
                        13000, 13000, "Traffic Chowk, Biratnagar-05, Morang", "Biratnagar-05", 26.4560, 87.2755,
                        ListingStatus.RENTED, null, PricingType.PER_MONTH, true, 3, 1, 1, 1.0, 600,
                        PropertyType.FLAT, RoomType.ENTIRE_PLACE, 18, 6, false, true, 4.3, 9,
                        List.of("WiFi", "24/7 Water", "Kitchen", "Parking"),
                        List.of("No pets"),
                        "https://images.unsplash.com/photo-1493809842364-78817add7ffb?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1484154218962-a197022b5858?w=900&h=600&fit=crop"),
                listing("Rejected Room Listing - Pricing Issue", "Rejected due to unrealistic pricing",
                        "Listing rejected during review because of inconsistent pricing information.",
                        1000, 0, "Biratnagar-09, Morang", "Biratnagar-09", 26.4465, 87.2670,
                        ListingStatus.REJECTED, "Rent amount is unrealistic for the listed property type.", PricingType.PER_MONTH, false, 1, 1, 1, 1.0, 120,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 40, 1, false, false, 0.0, 0,
                        List.of("24/7 Water"),
                        List.of("N/A"),
                        "https://images.unsplash.com/photo-1481277542470-605612bd2d61?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1455587734955-081b22074882?w=900&h=600&fit=crop"),
                listing("Furnished Apartment in Kathmandu Baneshwor", "Central apartment with amenities",
                        "Furnished 2BHK apartment in Baneshwor with easy access to offices, restaurants, and public transport.",
                        38000, 35000, "New Baneshwor, Kathmandu", "New Baneshwor, Kathmandu", 27.6886, 85.3420,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 4, 2, 2, 2.0, 1050,
                        PropertyType.APARTMENT, RoomType.ENTIRE_PLACE, 6, 6, true, true, 4.6, 22,
                        List.of("WiFi", "Hot Water", "Furnished", "Kitchen", "Parking", "CCTV", "Air Conditioning"),
                        List.of("No parties"),
                        "https://images.unsplash.com/photo-1522708323590-d24dbb6b0267?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1505693314120-0d443867891c?w=900&h=600&fit=crop"),
                listing("Lakeside Room in Pokhara", "Cozy room for travelers and students",
                        "Cozy room near Pokhara Lakeside, suitable for long-stay travelers or students. Quiet and scenic area.",
                        9000, 5000, "Lakeside, Pokhara-06, Kaski", "Lakeside, Pokhara", 28.2105, 83.9840,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 2, 1, 1, 1.0, 200,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 3, 1, true, true, 4.2, 8,
                        List.of("WiFi", "24/7 Water", "Furnished", "Balcony"),
                        List.of("No smoking"),
                        "https://images.unsplash.com/photo-1512915922686-57c11dde9b6b?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1505691938895-1758d7feb511?w=900&h=600&fit=crop"),
                listing("Family Flat in Dharan-16", "Comfortable flat near market",
                        "2BHK family flat in Dharan with nearby market and school access. Well ventilated and secure.",
                        16000, 15000, "Dharan-16, Sunsari", "Dharan-16", 26.8120, 87.2860,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 4, 2, 2, 2.0, 850,
                        PropertyType.FLAT, RoomType.ENTIRE_PLACE, 8, 6, true, true, 4.4, 11,
                        List.of("WiFi", "24/7 Water", "Kitchen", "Parking", "Balcony"),
                        List.of("Family preferred"),
                        "https://images.unsplash.com/photo-1493809842364-78817add7ffb?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1560448204-e02f11c3d0e2?w=900&h=600&fit=crop"),
                listing("Butwal Apartment near Traffic Chowk", "Modern apartment in Butwal",
                        "Modern 2BHK apartment in Butwal near Traffic Chowk. Good for families and professionals.",
                        19000, 19000, "Traffic Chowk, Butwal, Rupandehi", "Butwal", 27.7006, 83.4653,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 4, 2, 2, 2.0, 900,
                        PropertyType.APARTMENT, RoomType.ENTIRE_PLACE, 12, 6, true, true, 4.5, 9,
                        List.of("WiFi", "24/7 Water", "Parking", "Kitchen", "CCTV"),
                        List.of("No smoking"),
                        "https://images.unsplash.com/photo-1502672260266-1c1ef2d93688?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1484154218962-a197022b5858?w=900&h=600&fit=crop"),
                listing("Nightly Guest Room in Biratnagar", "Short stay room for visitors",
                        "Clean guest room available for nightly booking. Near Main Road with easy transport access.",
                        1800, 1000, "Main Road, Biratnagar-10, Morang", "Biratnagar-10", 26.4533, 87.2725,
                        ListingStatus.ACTIVE, null, PricingType.PER_NIGHT, true, 2, 1, 1, 1.0, 220,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 0, 0, true, true, 4.3, 25,
                        List.of("WiFi", "Hot Water", "Air Conditioning", "24/7 Water"),
                        List.of("No smoking", "ID required at check-in"),
                        "https://images.unsplash.com/photo-1522771739844-6a9f6d5f14af?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1505693416388-ac5ce068fe85?w=900&h=600&fit=crop"),
                listing("Unavailable House in Biratnagar-01", "House under renovation",
                        "Good family house currently unavailable due to renovation. Listed for visibility; will be available soon.",
                        26000, 25000, "Biratnagar-01, Morang", "Biratnagar-01", 26.4675, 87.2950,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 6, 3, 3, 2.0, 1500,
                        PropertyType.HOUSE, RoomType.ENTIRE_PLACE, 30, 6, false, true, 4.6, 4,
                        List.of("24/7 Water", "Parking", "Kitchen", "Balcony"),
                        List.of("Family preferred"),
                        "https://images.unsplash.com/photo-1570129477492-45c003edd2be?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1568605114967-8130f3a36994?w=900&h=600&fit=crop"),
                listing("Small Flat in Itahari-06", "Affordable 1BHK for couples",
                        "Small but comfortable 1BHK flat in Itahari. Suitable for couples or single professionals.",
                        10500, 10000, "Itahari-06, Sunsari", "Itahari-06", 26.6620, 87.2680,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 2, 1, 1, 1.0, 480,
                        PropertyType.FLAT, RoomType.ENTIRE_PLACE, 5, 3, true, true, 4.1, 6,
                        List.of("24/7 Water", "Kitchen", "Parking"),
                        List.of("No pets"),
                        "https://images.unsplash.com/photo-1493809842364-78817add7ffb?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1512917774080-9991f1c4c750?w=900&h=600&fit=crop"),
                listing("Verified Room near Koshi Hospital", "Clean room for hospital staff/students",
                        "Verified private room near Koshi Hospital area. Quiet environment and reliable amenities.",
                        8500, 8000, "Biratnagar-12, Morang", "Biratnagar-12", 26.4410, 87.2760,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 1, 1, 1, 1.0, 160,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 3, 1, true, true, 4.8, 17,
                        List.of("WiFi", "24/7 Water", "Furnished", "CCTV", "Hot Water"),
                        List.of("No smoking", "Quiet hours after 9 PM"),
                        "https://images.unsplash.com/photo-1522771739844-6a9f6d5f14af?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1505693416388-ac5ce068fe85?w=900&h=600&fit=crop"),
                listing("Spacious 2BHK in Biratnagar-18", "Great value family flat",
                        "Spacious 2BHK in Biratnagar-18 with two bathrooms and parking. Good sunlight and ventilation.",
                        16500, 16000, "Biratnagar-18, Morang", "Biratnagar-18", 26.4320, 87.2820,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 5, 2, 2, 2.0, 980,
                        PropertyType.FLAT, RoomType.ENTIRE_PLACE, 10, 6, true, true, 4.2, 5,
                        List.of("24/7 Water", "Parking", "Kitchen", "Balcony"),
                        List.of("Family preferred"),
                        "https://images.unsplash.com/photo-1560448204-e02f11c3d0e2?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1493809842364-78817add7ffb?w=900&h=600&fit=crop"),
                listing("Penthouse-style Apartment in Kathmandu", "Premium apartment with city view",
                        "Premium top-floor apartment with great city view, modern furnishings, and secure parking.",
                        55000, 55000, "Maitidevi, Kathmandu", "Maitidevi, Kathmandu", 27.7055, 85.3345,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, true, 4, 3, 3, 2.0, 1400,
                        PropertyType.APARTMENT, RoomType.ENTIRE_PLACE, 7, 12, true, true, 4.9, 28,
                        List.of("WiFi", "Hot Water", "Furnished", "Kitchen", "Parking", "Air Conditioning", "CCTV", "Balcony"),
                        List.of("No parties", "No smoking"),
                        "https://images.unsplash.com/photo-1502672260266-1c1ef2d93688?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1522708323590-d24dbb6b0267?w=900&h=600&fit=crop"),
                listing("Economical Room in Biratnagar-14", "Simple room for monthly stay",
                        "Economical private room for students or workers. Basic furniture and good water supply.",
                        4800, 2500, "Biratnagar-14, Morang", "Biratnagar-14", 26.4380, 87.2665,
                        ListingStatus.ACTIVE, null, PricingType.PER_MONTH, false, 1, 1, 1, 1.0, 140,
                        PropertyType.ROOM, RoomType.PRIVATE_ROOM, 2, 1, true, true, 3.6, 1,
                        List.of("24/7 Water", "Furnished"),
                        List.of("Keep clean"),
                        "https://images.unsplash.com/photo-1513694203232-719a280e022f?w=900&h=600&fit=crop",
                        "https://images.unsplash.com/photo-1493663284031-b7e3aefcae8e?w=900&h=600&fit=crop")
        );
    }

    private ListingSeed listing(
            String title, String tagline, String description,
            double rent, Integer deposit, String address, String area,
            double latitude, double longitude,
            ListingStatus status, String rejectionReason, PricingType pricingType,
            boolean verified, int maxGuests, int bedrooms, int beds, double bathrooms, int areaSqFt,
            PropertyType propertyType, RoomType roomType,
            int availableFromDaysAgo, int minStayMonths, boolean available, boolean active,
            double averageRating, int reviewCount,
            List<String> amenityNames, List<String> houseRules,
            String imageUrl, String secondaryImageUrl) {
        return new ListingSeed(title, tagline, description, rent, deposit, address, area, latitude, longitude,
                status, rejectionReason, pricingType, verified, maxGuests, bedrooms, beds, bathrooms, areaSqFt,
                propertyType, roomType, availableFromDaysAgo, minStayMonths, available, active,
                averageRating, reviewCount, amenityNames, houseRules, imageUrl, secondaryImageUrl);
    }

    private record AmenitySeed(String name, String description, AmenityCategory category, boolean featured) {
    }

    private record ListingSeed(
            String title,
            String tagline,
            String description,
            double rent,
            Integer deposit,
            String address,
            String area,
            double latitude,
            double longitude,
            ListingStatus status,
            String rejectionReason,
            PricingType pricingType,
            boolean verified,
            int maxGuests,
            int bedrooms,
            int beds,
            double bathrooms,
            int areaSqFt,
            PropertyType propertyType,
            RoomType roomType,
            int availableFromDaysAgo,
            int minStayMonths,
            boolean available,
            boolean active,
            double averageRating,
            int reviewCount,
            List<String> amenityNames,
            List<String> houseRules,
            String imageUrl,
            String secondaryImageUrl) {
    }
}
