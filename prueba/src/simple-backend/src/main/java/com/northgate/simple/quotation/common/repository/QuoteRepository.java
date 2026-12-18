package com.northgate.simple.quotation.common.repository;

import com.northgate.simple.quotation.common.entity.Quote;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Searches are built with QuoteSpecifications. */
public interface QuoteRepository extends JpaRepository<Quote, UUID>, JpaSpecificationExecutor<Quote> {
}
