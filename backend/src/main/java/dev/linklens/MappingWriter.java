package dev.linklens;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class MappingWriter {
  private final MappingRepository repository;

  public MappingWriter(MappingRepository repository) {
    this.repository = repository;
  }

  // Separate proxy/transaction for every attempt: a uniqueness violation cannot poison the next
  // attempt.
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public Mapping insert(Mapping mapping) {
    return repository.saveAndFlush(mapping);
  }
}
