package com.uxplima.auth.application.port;

import java.util.Optional;
import java.util.function.UnaryOperator;

import com.uxplima.auth.domain.protection.AddressTally;

public interface AddressTallies {

    Optional<AddressTally> find(String key);

    AddressTally change(String key, UnaryOperator<AddressTally> change);

    void clear(String key);
}
