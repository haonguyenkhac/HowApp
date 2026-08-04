package com.example.howapp.data.map

/**
 * Cờ bật/tắt các tính năng bản đồ còn đang thử nghiệm.
 *
 * Giữ mã nguồn lại thay vì xoá: bản đồ 3D đã dựng xong và compile được, chỉ là nguồn dữ liệu
 * địa hình chưa đủ tin cậy để bật cho người chơi. Xoá đi rồi viết lại thì mất công, còn để
 * một cờ ở đây thì bật lại chỉ mất một dòng.
 */
object MapFeatureFlags {

    /**
     * Bản đồ 3D + khai mở địa hình linh giới.
     *
     * Đang **tắt** vì phụ thuộc Overpass API công cộng: đó là dịch vụ tình nguyện, giới hạn
     * tần suất theo IP và không có SLA. Đã thêm xếp hàng, giãn nhịp và retry nhưng vẫn không
     * đủ tin cậy để một tính năng người chơi thấy được dựa vào nó.
     *
     * Muốn bật lại thì cần một trong hai điều kiện trước:
     * 1. Tự host Overpass, hoặc
     * 2. Tiền xử lý dữ liệu OSM sẵn thành hình học rồi phục vụ từ server riêng.
     */
    const val WORLD_GEOMETRY_3D_ENABLED = false

    /**
     * Dò linh địa (POI). Vẫn **bật** vì khác bản chất với địa hình: POI lưu vĩnh viễn xuống
     * Room theo ô lưới nên mỗi vùng chỉ cần tải đúng một lần, thất bại thì lần sau thử lại,
     * và trong lúc chưa có thì game vẫn chạy bình thường bằng spawn nền theo lưới.
     */
    const val LINH_DIA_DISCOVERY_ENABLED = true
}
