package com.propeers.exercises.model;

import java.util.List;

/**
 * Record representing a structured job entry parsed from unstructured job
 * descriptions.
 * 
 * @param title              The job title
 * @param techStack          List of technologies and skills required
 * @param minYearsExperience Minimum years of professional experience required
 */
public record JobEntry(
        String title,
        List<String> techStack,
        Integer minYearsExperience) {
}
