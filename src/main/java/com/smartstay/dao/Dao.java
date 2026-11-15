package com.smartstay.dao;

import java.util.List;
import java.util.Optional;

/** Generic read operations shared by every DAO (abstraction). */
public interface Dao<T, K> {

    Optional<T> findById(K id);

    List<T> findAll();
}
