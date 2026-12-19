package com.inventory.e2e;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.Platform;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/** A fresh Chrome per test, a few page actions, and evidence on disk when a test fails. */
abstract class BrowserTest {
    protected WebDriver driver;
    private WebDriverWait wait;

    @RegisterExtension
    final AfterTestExecutionCallback evidence = this::saveEvidence;

    @BeforeEach
    void openBrowser() {
        var options = new ChromeOptions();
        if (!Boolean.getBoolean("e2e.headed")) options.addArguments("--headless=new");
        options.addArguments("--window-size=1280,900");
        options.setExperimentalOption("prefs", Map.of(
                "credentials_enable_service", false,
                "profile.password_manager_leak_detection", false));
        var url = Stack.url();
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        driver.get(url);
    }

    @AfterEach
    void closeBrowser() {
        if (driver != null) driver.quit();
    }

    private void saveEvidence(ExtensionContext context) throws Exception {
        if (context.getExecutionException().isEmpty() || driver == null) return;
        var directory = Files.createDirectories(Path.of("target", "e2e-artifacts"));
        var name = context.getRequiredTestClass().getSimpleName() + "-" + context.getRequiredTestMethod().getName();
        Files.write(directory.resolve(name + ".png"),
                ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES));
        Files.writeString(directory.resolve(name + ".html"), driver.getPageSource());
    }

    /** Short suffix so that no test depends on data left by another. */
    protected static String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    protected static By id(String value) {
        return By.id(value);
    }

    protected static By testId(String value) {
        return By.cssSelector("[data-testid='" + value + "']");
    }

    protected static By cell(String rowTestId, String cssClass) {
        return By.cssSelector("[data-testid='" + rowTestId + "'] ." + cssClass);
    }

    protected WebElement visible(By locator) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
    }

    protected void click(By locator) {
        wait.until(ExpectedConditions.elementToBeClickable(locator)).click();
    }

    protected void type(String elementId, String text) {
        var input = visible(id(elementId));
        var selectAll = Platform.getCurrent().is(Platform.MAC) ? Keys.COMMAND : Keys.CONTROL;
        input.sendKeys(Keys.chord(selectAll, "a"), Keys.BACK_SPACE);
        input.sendKeys(text);
    }

    /** Selects the option whose label contains the text, waiting for options that load from the API. */
    protected void choose(String selectId, String label) {
        var option = By.xpath("//select[@id='" + selectId + "']/option[contains(., '" + label + "')]");
        var text = wait.until(ExpectedConditions.presenceOfElementLocated(option)).getText();
        new Select(driver.findElement(id(selectId))).selectByVisibleText(text);
    }

    protected void expectText(By locator, String text) {
        wait.until(ExpectedConditions.textToBePresentInElementLocated(locator, text));
    }

    protected void expectExactText(By locator, String text) {
        wait.until(ExpectedConditions.textToBe(locator, text));
    }

    protected boolean exists(By locator) {
        return !driver.findElements(locator).isEmpty();
    }

    protected void open(String page) {
        click(id("nav-" + page.toLowerCase()));
        expectExactText(By.tagName("h1"), page);
    }

    protected void signIn(String username) {
        type("username", username);
        type("password", Stack.PASSWORD);
        click(id("sign-in"));
        expectExactText(id("current-user"), username);
    }

    protected void signOut() {
        click(id("sign-out"));
        visible(id("sign-in"));
    }

    /** Calls the API from inside the page with the browser's own cookies and CSRF token. */
    protected long apiStatus(String method, String path, String jsonBody) {
        var script = """
                const [method, path, body, done] = arguments;
                (async () => {
                  const headers = {'Content-Type': 'application/json'};
                  if (method !== 'GET') {
                    headers['X-XSRF-TOKEN'] = (await (await fetch('/api/v1/auth/csrf')).json()).token;
                  }
                  done((await fetch(path, {method, headers, body})).status);
                })().catch(() => done(-1));
                """;
        return (Long) ((JavascriptExecutor) driver).executeAsyncScript(script, method, path, jsonBody);
    }

    // --- actions used by more than one flow ---

    protected void createUser(String username, String role) {
        open("Users");
        type("new-username", username);
        type("new-password", Stack.PASSWORD);
        choose("new-role", role);
        click(id("create-user"));
        visible(testId("user-" + username));
    }

    protected void createLocation(String name) {
        open("Locations");
        type("location-name", name);
        click(id("create-location"));
        visible(testId("location-" + name));
    }

    protected void createProduct(String sku, String minimum, String packCode, String packSize) {
        open("Products");
        type("product-sku", sku);
        type("product-name", "Cable " + sku);
        type("product-category", "Cables");
        choose("product-unit", "Metre");
        type("product-minimum", minimum);
        type("product-pack-code", packCode);
        type("product-pack-size", packSize);
        click(id("create-product"));
        visible(testId("product-" + sku));
    }
}
