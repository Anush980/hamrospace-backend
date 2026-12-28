package com.anush.hamrospace.core.seed;

import java.math.BigDecimal;
import java.util.List;
import java.util.Random;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.homeservice.entity.HomeService;
import com.anush.hamrospace.homeservice.entity.ServiceCategory;
import com.anush.hamrospace.homeservice.entity.ServiceOfferingTemplate;
import com.anush.hamrospace.homeservice.repository.HomeServiceRepository;
import com.anush.hamrospace.homeservice.repository.ServiceCategoryRepository;
import com.anush.hamrospace.homeservice.repository.ServiceOfferingTemplateRepository;
import com.anush.hamrospace.listing.util.SpatialUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Dev-only home service demo data. Invoked by {@link DevDataSeeder} when dev seeding is enabled.
 */
@Component
@Profile("dev")
@RequiredArgsConstructor
@Slf4j
public class DevHomeServiceSeeder {

    private final ServiceCategoryRepository categoryRepository;
    private final HomeServiceRepository homeServiceRepository;
    private final ServiceOfferingTemplateRepository templateRepository;
    private final SpatialUtils spatialUtils;

    @Transactional
    public void seed() {
        seedCategories();
        seedTemplates();
        seedProviders();
    }

    private void seedTemplates() {
        var defaults = java.util.Map.of(
                "Electrician", List.of("House wiring", "Fan installation", "Light fitting", "Switch & socket repair", "MCB & fuse repair", "Fault finding"),
                "Plumber", List.of("Tap repair", "Pipe leak repair", "Water tank cleaning", "Bathroom fitting", "Drain cleaning", "Geyser installation"),
                "Mover", List.of("Home shifting", "Office relocation", "Packing & unpacking", "Loading & unloading", "Furniture dismantling"),
                "Cleaning", List.of("Deep home cleaning", "Bathroom & kitchen cleaning", "Sofa & carpet cleaning", "Move-in / move-out cleaning", "Water tank cleaning")
        );
        for (var entry : defaults.entrySet()) {
            categoryRepository.findByNameIgnoreCaseAndDeletedAtIsNull(entry.getKey()).ifPresent(cat -> {
                for (String name : entry.getValue()) {
                    if (templateRepository.findByCategoryIdAndNameIgnoreCaseAndDeletedAtIsNull(cat.getId(), name).isEmpty()) {
                        ServiceOfferingTemplate tpl = new ServiceOfferingTemplate();
                        tpl.setCategory(cat);
                        tpl.setName(name);
                        tpl.setActive(true);
                        templateRepository.save(tpl);
                    }
                }
            });
        }
    }

    private void seedCategories() {
        // Dev defaults (ordered). "Carpenter" is intentionally removed from defaults.
        List<String[]> defaults = List.of(
                new String[]{"Electrician", "electrical_services", "Wiring, repair, installation"},
                new String[]{"Mover", "local_shipping", "Home shifting and transport"},
                new String[]{"Plumber", "plumbing", "Pipes, leaks, fittings"},
                new String[]{"Cleaning", "cleaning_services", "Home and office cleaning"}
        );
        for (String[] d : defaults) {
            if (categoryRepository.findByNameIgnoreCaseAndDeletedAtIsNull(d[0]).isEmpty()) {
                ServiceCategory c = new ServiceCategory();
                c.setName(d[0]);
                c.setIconKey(d[1]);
                c.setDescription(d[2]);
                c.setActive(true);
                categoryRepository.save(c);
            }
        }

        // Soft-remove old default "Carpenter" from dev so it doesn't show up.
        categoryRepository.findByNameIgnoreCaseAndDeletedAtIsNull("Carpenter").ifPresent(c -> {
            c.setActive(false);
            c.softDelete();
            categoryRepository.save(c);
            log.info("Removed default Carpenter home-service category (dev)");
        });
    }

    private void seedProviders() {
        if (homeServiceRepository.count() > 0) return;

        List<ServiceCategory> cats = categoryRepository.findByDeletedAtIsNullOrderByNameAsc();
        if (cats.isEmpty()) return;

        String[] names = {
                "Ramesh Shrestha", "Sita Karki", "Bikash Tamang", "Anita Gurung", "Dipak Adhikari",
                "Sunita Rai", "Prakash Thapa", "Nabin Lama", "Kabita Basnet", "Suman Maharjan"
        };
        String[] areas = {"Baneshwor", "Koteshwor", "Lalitpur", "Kalanki", "Chabahil", "Maharajgunj", "Kirtipur", "Bhaktapur"};
        double[][] coords = {
                {27.6947, 85.3390}, {27.6792, 85.3497}, {27.6667, 85.3167}, {27.6931, 85.2817},
                {27.7172, 85.3467}, {27.7361, 85.3300}, {27.6781, 85.2772}, {27.6710, 85.4298}
        };
        String[] phones = {"9801000001","9801000002","9801000003","9801000004","9801000005","9801000006","9801000007","9801000008","9801000009","9801000010"};
        String[] offers = {
                "General repair, installation, and maintenance.",
                "Emergency service available. Home visit.",
                "Affordable rates. Quality work guaranteed.",
                "Experienced professional. Same-day service."
        };

        Random rnd = new Random(42); // deterministic for dev
        for (int i = 0; i < names.length; i++) {
            ServiceCategory cat = cats.get(i % cats.size());
            HomeService hs = new HomeService();
            hs.setCategory(cat);
            hs.setName(names[i]);
            hs.setDescription(cat.getName() + " service provider in " + areas[i % areas.length] + ".");
            hs.setServicesOffered(offers[i % offers.length]);
            hs.setServiceCharge(BigDecimal.valueOf(300 + rnd.nextInt(12) * 50));
            hs.setPhoneNumber(phones[i]);
            hs.setWhatsappNumber(phones[i]);
            hs.setAddress(areas[i % areas.length] + ", Kathmandu Valley");
            hs.setCity(areas[i % areas.length]);
            hs.setLatitude(coords[i % coords.length][0]);
            hs.setLongitude(coords[i % coords.length][1]);
            hs.setLocation(spatialUtils.createPoint(hs.getLatitude(), hs.getLongitude()));
            hs.setPhotoUrl(null); // admin can add later
            hs.setActive(true);
            homeServiceRepository.save(hs);
        }
        log.info("Seeded {} home service providers", names.length);
    }
}
