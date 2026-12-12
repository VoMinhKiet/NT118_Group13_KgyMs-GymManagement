package com.kgyms.app.ui.member.nutrition

import com.kgyms.app.R

internal fun mealPhoto(id: String?): Int? = when (id) {
    "bf_oats" -> R.drawable.meal_bf_oats
    "bf_egg" -> R.drawable.meal_bf_egg
    "bf_tofu" -> R.drawable.meal_bf_tofu
    "bf_chicken" -> R.drawable.meal_bf_chicken
    "bf_fruit" -> R.drawable.meal_bf_fruit
    "lu_chicken" -> R.drawable.meal_lu_chicken
    "lu_tofu" -> R.drawable.meal_lu_tofu
    "lu_fish" -> R.drawable.meal_lu_fish
    "lu_veg" -> R.drawable.meal_lu_veg
    "lu_beans" -> R.drawable.meal_lu_beans
    "di_salmon" -> R.drawable.meal_di_salmon
    "di_tofu" -> R.drawable.meal_di_tofu
    "di_chicken" -> R.drawable.meal_di_chicken
    "di_egg" -> R.drawable.meal_di_egg
    "di_soup" -> R.drawable.meal_di_soup
    "sn_banana" -> R.drawable.meal_sn_banana
    "sn_fruit" -> R.drawable.meal_sn_fruit
    "sn_nuts" -> R.drawable.meal_sn_nuts
    "sn_eggs" -> R.drawable.meal_sn_eggs
    "bf_pho_ga" -> R.drawable.meal_bf_pho_ga
    "bf_chao_thit_bam" -> R.drawable.meal_bf_chao_thit_bam
    "bf_banh_mi_op_la" -> R.drawable.meal_bf_banh_mi_op_la
    "bf_pancake_yen_mach" -> R.drawable.meal_bf_pancake_yen_mach
    "lu_com_heo_nuong" -> R.drawable.meal_lu_com_heo_nuong
    "lu_com_bo_xao" -> R.drawable.meal_lu_com_bo_xao
    "lu_bun_ga_tron" -> R.drawable.meal_lu_bun_ga_tron
    "di_ca_hap_gung" -> R.drawable.meal_di_ca_hap_gung
    "di_mien_ga_nam" -> R.drawable.meal_di_mien_ga_nam
    "di_salad_ga_khoai" -> R.drawable.meal_di_salad_ga_khoai
    "sn_sinh_to_chuoi" -> R.drawable.meal_sn_sinh_to_chuoi
    "sn_sua_chua_granola" -> R.drawable.meal_sn_sua_chua_granola
    else -> null
}
