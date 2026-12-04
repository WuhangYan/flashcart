package com.flashcart;

import org.springframework.boot.SpringApplication;

public class TestFlashcartApplication {

    public static void main(String[] args) {
        SpringApplication.from(FlashcartApplication::main).with(TestcontainersConfiguration.class).run(args);
    }

}
