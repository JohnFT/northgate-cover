package com.northgate.simple.defaults.repositories;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.northgate.simple.defaults.models.entity.Quote;

/** Searches are built with QuoteSpecifications. */
public interface QuoteRepository extends JpaRepository<Quote, UUID>, JpaSpecificationExecutor<Quote> {
}
