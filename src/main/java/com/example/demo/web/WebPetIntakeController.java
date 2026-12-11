package com.example.demo.web;

import com.example.demo.dto.request.*;
import com.example.demo.entity.enums.ProductType;
import com.example.demo.exception.ApiException;
import com.example.demo.security.CurrentUser;
import com.example.demo.service.AdminPetIntakeService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Controller
public class WebPetIntakeController {
    private final CurrentUser current;
    private final AdminPetIntakeService intake;
    public WebPetIntakeController(CurrentUser current,AdminPetIntakeService intake) { this.current=current; this.intake=intake; }
    private String mode(String value) {
        if(!Set.of("existing","new","product").contains(value)) throw ApiException.invalid("Cách tạo hồ sơ không hợp lệ.");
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
        return form(model,mode(mode),productId==null?Map.of():Map.of("productId",productId));
    }
    @PostMapping("/admin/health/create")
    public String save(@RequestParam Map<String,String> f,Model model,RedirectAttributes flash) {
        current.admin(); String mode=mode(f.getOrDefault("mode","existing"));
        try {
            ProductCreateRequest product=null; PetCreateRequest pet=null;
            if(!"existing".equals(mode)) {
                pet=new PetCreateRequest(); pet.setSupplierId(id(f.get("supplierId")));
                pet.setBreed(f.get("breed")); pet.setAge(f.get("age")); pet.setGender(blank(f.get("gender"))?null:f.get("gender"));
                pet.setColor(f.get("color")); pet.setWeight(blank(f.get("weight"))?null:new BigDecimal(f.get("weight")));
                pet.setIsNeutered(f.containsKey("isNeutered")); pet.setVaccinationStatus(f.get("vaccinationStatus"));
                if("new".equals(mode)) product=new ProductCreateRequest(id(f.get("categoryId")),ProductType.pet,f.get("name"),f.get("description"),
                    blank(f.get("price"))?null:new BigDecimal(f.get("price")),1,blank(f.get("imageUrl"))?null:f.get("imageUrl").trim());
            }
            HealthRecordCreateRequest health=null;
            if("existing".equals(mode) || List.of("recordDate","recordType","healthDescription","vetName").stream().anyMatch(k->!blank(f.get(k)))) {
                if(blank(f.get("recordDate")) || blank(f.get("recordType"))) throw ApiException.invalid("Vui lòng nhập đủ ngày khám và loại bản ghi sức khỏe.");
                health=new HealthRecordCreateRequest(LocalDate.parse(f.get("recordDate")),f.get("recordType"),f.get("healthDescription"),f.get("vetName"));
            }
            long petId=intake.save(mode,id(f.get("petId")),id(f.get("productId")),product,pet,health);
            flash.addFlashAttribute("successMessage","existing".equals(mode)?"Đã thêm bản ghi sức khỏe.":"Đã tạo hồ sơ thú cưng. Bạn có thể mở bán khi thông tin đã sẵn sàng.");
            return "redirect:/admin/pets/"+petId;
        } catch(ApiException e) {
            if(e.getStatus()==401 || e.getStatus()==403) throw e;
            model.addAttribute("errorMessage",e.getMessage());
        } catch(IllegalArgumentException | java.time.format.DateTimeParseException e) {
            model.addAttribute("errorMessage","Vui lòng kiểm tra mã lựa chọn, giá bán, cân nặng và ngày khám.");
        }
        return form(model,mode,f);
    }
    private static boolean blank(String s) { return s==null || s.isBlank(); }
    private static Long id(String s) { return blank(s)?null:Long.valueOf(s); }
}
