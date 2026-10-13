package com.fleetsync.service.impl;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.fleetsync.service.SequenceService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SequenceServiceImpl implements SequenceService {

    private final JdbcClient jdbcClient;

    @Override
    public long next(BusinessSequence sequence) {
        // El nombre proviene de un enum cerrado, nunca de la entrada del usuario.
        return jdbcClient.sql("SELECT nextval('" + sequence.sequenceName() + "')")
                .query(Long.class)
                .single();
    }
}
