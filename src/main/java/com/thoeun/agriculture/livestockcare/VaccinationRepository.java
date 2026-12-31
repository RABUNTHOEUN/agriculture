package com.thoeun.agriculture.livestockcare;

import org.springframework.data.jpa.repository.JpaRepository;

public interface VaccinationRepository extends JpaRepository<Vaccination, Long> {

    java.util.Optional<Vaccination> findFirstByLivestockOrderByVaccinationDateDesc(com.thoeun.agriculture.models.Livestock livestock);
}
