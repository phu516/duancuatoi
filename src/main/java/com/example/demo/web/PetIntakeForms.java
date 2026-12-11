package com.example.demo.web;

import com.example.demo.dto.request.*;
import com.example.demo.exception.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Shared parsing for the product form and existing-product profile form. */
final class PetIntakeForms {
    private PetIntakeForms() {}
    static boolean blank(String s) { return s==null || s.isBlank(); }
    static Long id(String s) { return blank(s)?null:Long.valueOf(s); }
    static PetCreateRequest pet(Map<String,String> f) {
        var p=new PetCreateRequest(); p.setSupplierId(id(f.get("supplierId")));
        p.setBreed(f.get("breed")); p.setAge(f.get("age"));
        p.setGender(blank(f.get("gender"))?null:f.get("gender")); p.setColor(f.get("color"));
        p.setWeight(blank(f.get("weight"))?null:new BigDecimal(f.get("weight")));
        p.setIsNeutered(f.containsKey("isNeutered")); p.setVaccinationStatus(f.get("vaccinationStatus"));
        return p;
    }
    static HealthRecordCreateRequest health(Map<String,String> f,boolean required) {
        if(!required && List.of("recordDate","recordType","healthDescription","vetName").stream().allMatch(k->blank(f.get(k)))) return null;
        if(blank(f.get("recordDate")) || blank(f.get("recordType"))) throw ApiException.invalid("Vui lòng nhập đủ ngày khám và loại bản ghi sức khỏe.");
        return new HealthRecordCreateRequest(LocalDate.parse(f.get("recordDate")),f.get("recordType"),f.get("healthDescription"),f.get("vetName"));
    }
}
