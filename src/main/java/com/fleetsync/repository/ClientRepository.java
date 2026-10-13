package com.fleetsync.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.fleetsync.entity.Client;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.DocumentType;

public interface ClientRepository extends JpaRepository<Client, UUID>, JpaSpecificationExecutor<Client> {

    Optional<Client> findByDocumentTypeAndDocumentNumber(DocumentType documentType, String documentNumber);

    Optional<Client> findByEmailIgnoreCase(String email);

    Optional<Client> findByUserAccount(UserAccount userAccount);

    Optional<Client> findByUserAccountId(UUID userAccountId);
}
