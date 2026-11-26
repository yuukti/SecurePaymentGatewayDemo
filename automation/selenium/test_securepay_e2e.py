"""
SecurePay Integrity Lab — Python Selenium E2E Security Automation Suite
Supports Chrome and Firefox via BROWSER=chrome|firefox environment variable.
Captures screenshots automatically on failure in ./screenshots/.
"""
import os
import time
import pytest
import requests
from selenium import webdriver
from selenium.webdriver.common.by import By
from selenium.webdriver.support.ui import WebDriverWait
from selenium.webdriver.support import expected_conditions as EC

BASE_URL = os.getenv("BASE_URL", "https://localhost")
BROWSER = os.getenv("BROWSER", "chrome").lower()
SCREENSHOT_DIR = os.path.join(os.path.dirname(__file__), "screenshots")
os.makedirs(SCREENSHOT_DIR, exist_ok=True)


@pytest.fixture
def driver(request):
    if BROWSER == "firefox":
        opts = webdriver.FirefoxOptions()
        opts.add_argument("--headless")
        opts.accept_insecure_certs = os.getenv("ALLOW_LOCAL_SELF_SIGNED", "false").lower() == "true"
        drv = webdriver.Firefox(options=opts)
    else:
        opts = webdriver.ChromeOptions()
        opts.add_argument("--headless=new")
        opts.add_argument("--window-size=1440,900")
        if os.getenv("ALLOW_LOCAL_SELF_SIGNED", "false").lower() == "true":
            opts.set_capability("acceptInsecureCerts", True)
        drv = webdriver.Chrome(options=opts)

    drv.implicitly_wait(5)
    yield drv
    if request.node.rep_call.failed if hasattr(request.node, "rep_call") else False:
        drv.save_screenshot(os.path.join(SCREENSHOT_DIR, f"fail_{request.node.name}_{int(time.time())}.png"))
    drv.quit()


@pytest.hookimpl(tryfirst=True, hookwrapper=True)
def pytest_runtest_makereport(item, call):
    outcome = yield
    rep = outcome.get_result()
    setattr(item, f"rep_{rep.when}", rep)


def test_admin_and_customer_security_workflow(driver):
    wait = WebDriverWait(driver, 15)
    driver.get(f"{BASE_URL}/login")

    # 1. Admin Login
    wait.until(EC.presence_of_element_located((By.NAME, "email"))).send_keys("admin@securepay.demo")
    driver.find_element(By.NAME, "password").send_keys("Admin@12345")
    driver.find_element(By.CSS_SELECTOR, "button[type='submit']").click()
    wait.until(EC.presence_of_element_located((By.ID, "main-heading")))
    assert "Dashboard" in driver.find_element(By.ID, "main-heading").text

    # Logout Admin
    driver.find_element(By.XPATH, "//button[contains(., 'Sign Out')]").click()
    wait.until(EC.url_contains("/login"))

    # 2. Customer Login
    driver.find_element(By.NAME, "email").send_keys("customer@securepay.demo")
    driver.find_element(By.NAME, "password").send_keys("Customer@12345")
    driver.find_element(By.CSS_SELECTOR, "button[type='submit']").click()
    wait.until(EC.presence_of_element_located((By.ID, "main-heading")))

    # 3. Manipulate displayed localStorage role in browser and confirm Admin API remains blocked
    driver.execute_script(
        "localStorage.setItem('sp_demo_display_cache', JSON.stringify({userCode:'CUST-1002', roles:['ADMIN']}));"
    )
    driver.get(f"{BASE_URL}/customers")
    wait.until(EC.presence_of_element_located((By.ID, "main-heading")))
    assert "Customer & User Management" not in driver.find_element(By.ID, "main-heading").text

    # 4. Logout & verify redirect to login
    driver.find_element(By.XPATH, "//button[contains(., 'Sign Out')]").click()
    wait.until(EC.url_contains("/login"))
