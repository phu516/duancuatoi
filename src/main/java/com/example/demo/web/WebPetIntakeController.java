package com.example.demo.web;

import com.example.demo.exception.ApiException;
import com.example.demo.security.CurrentUser;
import com.example.demo.service.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.time.*;
import java.util.*;

@Controller
public class WebPetIntakeController {
    private final CurrentUser current;
    private final AdminPetIntakeService intake;
    public WebPetIntakeController(CurrentUser current,AdminPetIntakeService intake) { this.current=current; this.intake=intake; }
    private String mode(String value) {
        if(!Set.of("existing","product").contains(value)) throw ApiException.invalid("Cách tạo hồ sơ không hợp lệ.");
        return value;
    }
    private String form(Model model,String mode,Map<String,String> values) {
        model.addAttribute("mode",mode); model.addAttribute("values",values);
        model.addAllAttributes(intake.choices()); model.addAttribute("today",LocalDate.now(ZoneOffset.UTC));
        model.addAttribute("isAdmin",true); return "admin-health-new";
    }
    @GetMapping("/admin/health/new")
    public String create(@RequestParam(defaultValue="existing") String mode,@RequestParam(required=false) String productId,Model model) {
        current.admin();
        if("new".equals(mode)) return "redirect:/admin/products/new?productType=pet";
        if("product".equals(mode)) {
            if(PetIntakeForms.blank(productId)) return "redirect:/admin/products";
            return "redirect:/admin/products/"+InputRules.id(PetIntakeForms.id(productId))+"/pet/new";
        }
        return form(model,mode(mode),Map.of());
    }
    @GetMapping("/admin/products/{id}/pet/new")
    public String profile(@PathVariable long id,Model model) {
        current.admin(); return form(model,"product",Map.of("productId",Long.toString(InputRules.id(id))));
    }
    @PostMapping("/admin/health/create")
    public String save(@RequestParam Map<String,String> f,Model model,RedirectAttributes flash) {
        current.admin(); String mode=mode(f.getOrDefault("mode","existing"));
        try {
            long petId=intake.save(mode,PetIntakeForms.id(f.get("petId")),PetIntakeForms.id(f.get("productId")),null,
                "product".equals(mode)?PetIntakeForms.pet(f):null,PetIntakeForms.health(f,"existing".equals(mode)));
            flash.addFlashAttribute("successMessage","existing".equals(mode)?"Đã thêm bản ghi sức khỏe.":"Đã bổ sung hồ sơ cho sản phẩm thú cưng.");
            return "redirect:/admin/pets/"+petId;
        } catch(ApiException e) {
            if(e.getStatus()==401 || e.getStatus()==403) throw e;
            model.addAttribute("errorMessage",e.getMessage());
        } catch(IllegalArgumentException | java.time.format.DateTimeParseException e) {
            model.addAttribute("errorMessage","Vui lòng kiểm tra lựa chọn, cân nặng và ngày khám.");
        }
        return form(model,mode,f);
    }
}
