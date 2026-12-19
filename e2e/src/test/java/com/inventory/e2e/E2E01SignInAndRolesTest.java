package com.inventory.e2e;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;

import static org.assertj.core.api.Assertions.assertThat;

class E2E01SignInAndRolesTest extends BrowserTest {

    @Test
    void usersSignInAndSeeOnlyWhatTheirRoleAllows() {
        var manager = "manager-" + unique();

        type("username", Stack.ADMIN);
        type("password", "not-the-password");
        click(id("sign-in"));
        expectText(By.cssSelector("[role='alert']"), "Invalid username or password");
        assertThat(exists(id("sign-out"))).isFalse();

        signIn(Stack.ADMIN);
        expectExactText(id("current-role"), "ADMIN");
        createUser(manager, "Manager");
        signOut();

        signIn(manager);
        expectExactText(id("current-role"), "MANAGER");
        assertThat(exists(id("nav-users"))).isFalse();
        open("Products");
        assertThat(exists(id("create-product"))).isFalse();
        open("Locations");
        assertThat(exists(id("create-location"))).isFalse();
        // hiding controls is not the protection: the server itself must refuse
        assertThat(apiStatus("POST", "/api/v1/admin/users",
                "{\"username\":\"intruder\",\"password\":\"e2e-password-123\",\"role\":\"ADMIN\"}")).isEqualTo(403);
        assertThat(apiStatus("POST", "/api/v1/locations", "{\"name\":\"Intruder\"}")).isEqualTo(403);

        signOut();
        assertThat(apiStatus("GET", "/api/v1/auth/me", null)).isEqualTo(401);
        driver.navigate().refresh();
        visible(id("sign-in"));
    }
}
