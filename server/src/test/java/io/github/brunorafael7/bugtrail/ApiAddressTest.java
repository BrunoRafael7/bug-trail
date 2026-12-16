package io.github.brunorafael7.bugtrail;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.brunorafael7.bugtrail.client.ApiAddress;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ApiAddressTest {

    @ParameterizedTest
    @CsvSource({
        "http://127.0.0.1:8001, true", "http://localhost:3000, true", "http://[::1]:80, true",
        "http://localhost:8080/shop, true", "https://example.com, false", "http://192.168.0.5, false",
        "ftp://localhost, false", "http://localhost.example.com, false", "127.0.0.1:8001, false",
        "http://localhost:abc, false", "http://localhost@example.com, false",
        "http://127.0.0.1.example.com, false", "http://localhost/?a=1, false", "'', false"
    })
    void onlyThisComputerCanBeTested(String address, boolean usable) {
        assertEquals(usable, ApiAddress.problem(address).isEmpty());
    }
}
