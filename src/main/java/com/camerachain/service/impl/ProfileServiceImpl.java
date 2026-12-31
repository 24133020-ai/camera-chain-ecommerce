package com.camerachain.service.impl;

import com.camerachain.dto.AddressForm;
import com.camerachain.dto.ProfileForm;
import com.camerachain.entity.User;
import com.camerachain.entity.UserAddress;
import com.camerachain.repository.UserAddressRepository;
import com.camerachain.repository.UserRepository;
import com.camerachain.service.BusinessException;
import com.camerachain.service.FileStorageService;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.user.ProfileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Transactional
public class ProfileServiceImpl implements ProfileService {
    public static final int MAX_ADDRESSES = 6;
    private final UserRepository users;
    private final UserAddressRepository addressRepo;
    private final FileStorageService storage;

    public ProfileServiceImpl(UserRepository users, UserAddressRepository addressRepo, FileStorageService storage) {
        this.users = users;
        this.addressRepo = addressRepo;
        this.storage = storage;
    }

    @Override
    public User getUser(Long id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng"));
    }

    @Override
    public User getPublicUser(Long id) {
        return users.findById(id).filter(u -> u.isEnabled() && !u.isLocked())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng"));
    }

    @Override
    public void updateProfile(Long userId, ProfileForm form) {
        User user = getUser(userId);
        user.setFullName(form.getFullName().trim());
        user.setPhone(blankToNull(form.getPhone()));
        user.setBio(blankToNull(form.getBio()));
        if (form.getAvatar() != null && !form.getAvatar().isEmpty()) {
            user.setAvatarUrl(storage.upload(form.getAvatar(), "avatars", false).url());
        }
        if (form.getCover() != null && !form.getCover().isEmpty()) {
            user.setCoverUrl(storage.upload(form.getCover(), "covers", false).url());
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    @Override
    public List<UserAddress> addresses(Long userId) {
        return addressRepo.findByUserIdOrderByDefaultAddressDescIdAsc(userId);
    }

    @Override
    public UserAddress getAddress(Long userId, Long addressId) {
        return addressRepo.findByIdAndUserId(addressId, userId) // chặn sửa địa chỉ của người khác
                .orElseThrow(() -> new NotFoundException("Không tìm thấy địa chỉ"));
    }

    @Override
    public void saveAddress(Long userId, AddressForm form) {
        UserAddress address;
        if (form.getId() == null) {
            if (addressRepo.countByUserId(userId) >= MAX_ADDRESSES) {
                throw new BusinessException("Mỗi tài khoản tối đa " + MAX_ADDRESSES + " địa chỉ.");
            }
            address = new UserAddress();
            address.setUser(users.getReferenceById(userId));
            address.setDefaultAddress(addressRepo.countByUserId(userId) == 0);
        } else {
            address = getAddress(userId, form.getId());
        }
        address.setRecipientName(form.getRecipientName().trim());
        address.setPhone(form.getPhone());
        address.setProvince(form.getProvince().trim());
        address.setDistrict(form.getDistrict().trim());
        address.setWard(form.getWard().trim());
        address.setDetail(form.getDetail().trim());
        addressRepo.save(address);
        if (form.isDefaultAddress()) setDefaultAddress(userId, address.getId());
    }

    @Override
    public void deleteAddress(Long userId, Long addressId) {
        UserAddress address = getAddress(userId, addressId);
        addressRepo.delete(address);
        addressRepo.flush();
        if (address.isDefaultAddress()) {
            addresses(userId).stream().findFirst().ifPresent(a -> a.setDefaultAddress(true));
        }
    }

    @Override
    public void setDefaultAddress(Long userId, Long addressId) {
        getAddress(userId, addressId);
        addresses(userId).forEach(a -> a.setDefaultAddress(a.getId().equals(addressId)));
    }
}
