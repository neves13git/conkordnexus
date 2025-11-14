package com.conkord.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.conkord.backend.model.Interaction;

public interface InteractionRepository extends JpaRepository<Interaction, Long> {
}