package com.poultry.backend.config;

import com.poultry.backend.entity.Breed;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

@Component
public class StringToBreedConverter implements Converter<String, Breed> {

    @Override
    public Breed convert(String source) {
        return Breed.fromValue(source);
    }
}
