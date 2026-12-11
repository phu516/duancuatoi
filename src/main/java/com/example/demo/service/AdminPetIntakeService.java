package com.example.demo.service;

import com.example.demo.dto.request.*;
import com.example.demo.entity.enums.ProductType;
import com.example.demo.exception.ApiException;
import com.example.demo.repository.ShopRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** Keeps the product, pet and optional first health record in one transaction. */
@Service
public class AdminPetIntakeService {
    private final ProductService products;
    private final PetService pets;
    private final ShopAccess access;
    private final ShopRepository db;
    public AdminPetIntakeService(ProductService products,PetService pets,ShopAccess access,ShopRepository db) {
        this.products=products; this.pets=pets; this.access=access; this.db=db;
    }
    @Transactional(readOnly=true)
    public Map<String,Object> choices() {
        access.admin();
        return Map.of(
            "petChoices",db.rows("SELECT t.id,p.name,t.breed FROM pets t JOIN products p ON p.id=t.product_id ORDER BY p.name,t.id"),
            "draftChoices",db.rows("SELECT p.id,p.name FROM products p WHERE p.product_type='pet' AND p.is_active=false AND p.stock_quantity=1 AND NOT EXISTS (SELECT 1 FROM pets t WHERE t.product_id=p.id) ORDER BY p.name,p.id"),
            "supplierChoices",db.rows("SELECT id,name FROM suppliers ORDER BY name,id"));
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public long createProduct(ProductCreateRequest product,PetCreateRequest pet,HealthRecordCreateRequest health,boolean publish) {
        save("new",null,null,product,pet,health);
        long productId=pet.getProductId();
        if(publish) products.status(productId,new ActiveStatusRequest(true));
        return productId;
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public long save(String mode,Long petId,Long productId,ProductCreateRequest product,PetCreateRequest pet,HealthRecordCreateRequest health) {
        access.admin(); access.lockUser();
        ShopRules.choice(mode,"Cách tạo hồ sơ","existing","new","product");
        if("existing".equals(mode)) {
            long id=InputRules.id(petId);
            if(health==null) throw ApiException.invalid("Vui lòng nhập ngày khám và loại bản ghi.");
            pets.addHealth(id,health); return id;
        }
        if("new".equals(mode)) {
            if(product==null || product.productType()!=ProductType.pet) throw ApiException.invalid("Cần thông tin thú cưng mới.");
            productId=products.create(new ProductCreateRequest(product.categoryId(),ProductType.pet,product.name(),product.description(),product.price(),1,product.imageUrl())).id();
        }
        pet.setProductId(InputRules.id(productId));
        long id=((Number)pets.create(pet).get("id")).longValue();
        if(health!=null) pets.addHealth(id,health);
        return id;
    }
}
