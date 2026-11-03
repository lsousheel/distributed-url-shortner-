package dev.linklens;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MappingRepository extends JpaRepository<Mapping, Long> {
  Optional<Mapping> findByCode(String code);
}
