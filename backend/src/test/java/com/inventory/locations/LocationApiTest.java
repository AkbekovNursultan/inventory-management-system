package com.inventory.locations;

import com.inventory.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LocationApiTest extends IntegrationTest {
    private static final String LOCATIONS = "/api/v1/locations";

    @Test
    void activeNamesAreUniqueIgnoringCase() throws Exception {
        var admin = admin();
        createLocation(admin, "Main");
        var other = createLocation(admin, "Other");

        assertThat(admin.post(LOCATIONS, Map.of("name", " MAIN ")).status()).isEqualTo(409);
        assertThat(admin.put(LOCATIONS + "/" + other, Map.of("name", "main")).status()).isEqualTo(409);
    }

    @Test
    void deactivatedNameCanBeReusedButThenBlocksReactivation() throws Exception {
        var admin = admin();
        var old = createLocation(admin, "Main");
        admin.patch(LOCATIONS + "/" + old + "/status", Map.of("active", false));
        createLocation(admin, "Main");

        var response = admin.patch(LOCATIONS + "/" + old + "/status", Map.of("active", true));

        assertThat(response.status()).isEqualTo(409);
    }

    @Test
    void inactiveLocationsAreListedOnlyOnRequest() throws Exception {
        var admin = admin();
        var id = createLocation(admin, "Main");
        admin.patch(LOCATIONS + "/" + id + "/status", Map.of("active", false));

        assertThat(admin.get(LOCATIONS).body().size()).isZero();
        assertThat(admin.get(LOCATIONS + "?includeInactive=true").body().size()).isEqualTo(1);
        assertThat(auditCount("LOCATION_DEACTIVATED")).isEqualTo(1);
    }

    @Test
    void locationHoldingStockCannotBeDeactivated() throws Exception {
        var admin = admin();
        var location = createLocation(admin, "Main");
        var product = createProduct(admin, "A", "PIECE", List.of()).id();
        jdbc.update("INSERT INTO stock_balance VALUES (?, ?, 1)", product, location);

        var response = admin.patch(LOCATIONS + "/" + location + "/status", Map.of("active", false));

        assertThat(response.status()).isEqualTo(409);
        assertThat(admin.get(LOCATIONS + "/" + location).body().get("active").asBoolean()).isTrue();
    }

    @Test
    void validatesNamesAndRestrictsChangesToAdministrators() throws Exception {
        var admin = admin();
        var id = createLocation(admin, "Main");
        var manager = manager("maria");

        assertThat(admin.post(LOCATIONS, Map.of("name", " ")).status()).isEqualTo(400);
        assertThat(admin.post(LOCATIONS, Map.of("name", "x".repeat(161))).status()).isEqualTo(400);
        assertThat(manager.get(LOCATIONS).status()).isEqualTo(200);
        assertThat(manager.post(LOCATIONS, Map.of("name", "B")).status()).isEqualTo(403);
        assertThat(manager.put(LOCATIONS + "/" + id, Map.of("name", "B")).status()).isEqualTo(403);
        assertThat(manager.patch(LOCATIONS + "/" + id + "/status", Map.of("active", false)).status()).isEqualTo(403);
    }
}
