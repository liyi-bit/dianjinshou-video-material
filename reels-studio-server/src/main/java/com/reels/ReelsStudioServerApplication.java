package com.reels;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ReelsStudioServerApplication {

	public static void main(String[] args) {
		SpringApplication.run(ReelsStudioServerApplication.class, args);
	}

}
