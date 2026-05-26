package com.example.sampleapplication;

import org.junit.jupiter.api.Test;

/**
 * Test to cover the main() method of SampleapplicationApplication.
 */
class SampleapplicationApplicationMainTest {

    @Test
    void main_startsApplicationSuccessfully() {
        SampleapplicationApplication.main(new String[]{
                "--spring.profiles.active=test",
                "--server.port=0"
        });
    }
}
