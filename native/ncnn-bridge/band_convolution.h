// Copyright (c) 2026 Christian Kierdorf
// SPDX-License-Identifier: MIT

// A convolution that splits its output into bands and computes the bands on several threads.
//
// NCNN distributes a convolution over threads by output channels, on arm64 in groups of eight.
// A convolution with eight output channels or fewer is therefore computed on one thread whatever
// the thread count - and the Basic Pitch network spends two thirds of its time in such layers
// (3x39 with 8 channels in and out, the low-pass filters of the constant-Q transform, the
// convolutions with one output channel).
//
// This layer takes the place of NCNN's Convolution in a network (Net::register_custom_layer). It
// holds NCNN's own convolution, without padding, and
//   - pads the input itself, exactly as NCNN would,
//   - cuts the output into as many bands as there are threads, along the height, or along the
//     width if the picture is one row high,
//   - lets NCNN's convolution compute each band from the part of the input the band needs.
// Each output value is computed by the same code from the same input values as without the
// bands, so the results are the same bit for bit (BasicPitchOnDeviceTest checks it on a device).
// Passed on unchanged are the layers NCNN distributes well by itself, small ones, 3x3
// convolutions (see load_param) and ones with a padding mode this layer does not know.
//
// Only with OpenMP (Android). The desktop library is built without it and does not use this.

#ifndef BLUESHARP_BAND_CONVOLUTION_H
#define BLUESHARP_BAND_CONVOLUTION_H

#ifdef _OPENMP

#include <string.h>

#include <vector>

#include "layer.h"
#include "mat.h"
#include "modelbin.h"
#include "option.h"
#include "paramdict.h"

namespace bluesharp {

class BandConvolution : public ncnn::Layer {
public:
    BandConvolution() : inner(ncnn::create_layer_cpu("Convolution")) {
        one_blob_only = true;
        support_inplace = false;
        takeOverFlags();
    }

    ~BandConvolution() override { delete inner; }

    int load_param(const ncnn::ParamDict& pd) override {
        num_output = pd.get(0, 0);
        kernel_w = pd.get(1, 0);
        kernel_h = pd.get(11, kernel_w);
        dilation_w = pd.get(2, 1);
        dilation_h = pd.get(12, dilation_w);
        stride_w = pd.get(3, 1);
        stride_h = pd.get(13, stride_w);
        pad_left = pd.get(4, 0);
        pad_right = pd.get(15, pad_left);
        pad_top = pd.get(14, pad_left);
        pad_bottom = pd.get(16, pad_top);
        pad_value = pd.get(18, 0.f);
        const int weight_data_size = pd.get(6, 0);
        const int dynamic_weight = pd.get(19, 0);

        const int kernel = kernel_w * kernel_h;
        num_input = num_output > 0 && kernel > 0 ? weight_data_size / (num_output * kernel) : 0;
        // NCNN computes these with the Winograd transform, in tiles: there the rounding of a value
        // depends on where in the picture it lies, and bands would change the last digit.
        const bool winograd = kernel_w == 3 && kernel_h == 3 && dilation_w == 1 && dilation_h == 1
                              && stride_w == 1 && stride_h == 1;
        // Negative paddings are NCNN's modes that depend on the input size ("same").
        banded = num_output > 0 && num_output <= kMaxOutputChannels && !dynamic_weight && pad_left >= 0
                 && pad_right >= 0 && pad_top >= 0 && pad_bottom >= 0 && num_input > 0
                 && !winograd;

        int ret;
        if (banded) {
            ncnn::ParamDict unpadded = pd;
            unpadded.set(4, 0);
            unpadded.set(15, 0);
            unpadded.set(14, 0);
            unpadded.set(16, 0);
            ret = inner->load_param(unpadded);
        } else {
            ret = inner->load_param(pd);
        }
        takeOverFlags();
        return ret;
    }

    int load_model(const ncnn::ModelBin& mb) override { return inner->load_model(mb); }

    int create_pipeline(const ncnn::Option& opt) override {
        int ret = inner->create_pipeline(opt);
        takeOverFlags();
        return ret;
    }

    int destroy_pipeline(const ncnn::Option& opt) override { return inner->destroy_pipeline(opt); }

    int forward(const ncnn::Mat& bottom_blob, ncnn::Mat& top_blob, const ncnn::Option& opt) const override {
        if (!banded) {
            return inner->forward(bottom_blob, top_blob, opt);
        }

        // The padded input, as NCNN's convolution makes it for itself.
        ncnn::Mat padded = bottom_blob;
        if (pad_left > 0 || pad_right > 0 || pad_top > 0 || pad_bottom > 0) {
            ncnn::Option opt_pad = opt;
            opt_pad.blob_allocator = opt.workspace_allocator;
            ncnn::copy_make_border(bottom_blob, padded, pad_top, pad_bottom, pad_left, pad_right,
                                   ncnn::BORDER_CONSTANT, pad_value, opt_pad);
            if (padded.empty()) return -100;
        }

        const int extent_w = dilation_w * (kernel_w - 1) + 1;
        const int extent_h = dilation_h * (kernel_h - 1) + 1;
        const int outw = (padded.w - extent_w) / stride_w + 1;
        const int outh = (padded.h - extent_h) / stride_h + 1;
        const bool along_h = outh > 1;
        const int length = along_h ? outh : outw;
        const long long work = (long long)outw * outh * num_output * num_input * kernel_w * kernel_h;
        int bands = opt.num_threads;
        if (bands > length / kMinBandLength) bands = length / kMinBandLength;
        if (padded.dims != 3 || outw < 1 || outh < 1 || bands < 2 || work < kMinWork) {
            return inner->forward(padded, top_blob, opt);
        }

        // The bands allocate from the heap: the allocators of the network are made for one thread
        // at a time (the workspace one has no lock).
        ncnn::Option opt_band = opt;
        opt_band.num_threads = 1;
        opt_band.blob_allocator = 0;
        opt_band.workspace_allocator = 0;

        std::vector<ncnn::Mat> results(bands);
        std::vector<int> failed(bands, 0);
        const size_t elemsize = padded.elemsize;
        #pragma omp parallel for num_threads(bands) schedule(static, 1)
        for (int b = 0; b < bands; b++) {
            const int from = (int)((long)length * b / bands);
            const int to = (int)((long)length * (b + 1) / bands);
            // What of the padded input the outputs [from, to) read.
            const int stride = along_h ? stride_h : stride_w;
            const int extent = along_h ? extent_h : extent_w;
            const int first = from * stride;
            const int count = (to - 1 - from) * stride + extent;

            ncnn::Mat part;
            if (along_h) {
                part.create(padded.w, count, padded.c, elemsize, padded.elempack);
            } else {
                part.create(count, padded.h, padded.c, elemsize, padded.elempack);
            }
            if (part.empty()) {
                failed[b] = -100;
                continue;
            }
            for (int q = 0; q < padded.c; q++) {
                const ncnn::Mat src = padded.channel(q);
                ncnn::Mat dst = part.channel(q);
                if (along_h) {
                    memcpy(dst.data, (const unsigned char*)src.data + (size_t)first * padded.w * elemsize,
                           (size_t)count * padded.w * elemsize);
                } else {
                    for (int y = 0; y < padded.h; y++) {
                        memcpy((unsigned char*)dst.data + (size_t)y * count * elemsize,
                               (const unsigned char*)src.data + ((size_t)y * padded.w + first) * elemsize,
                               (size_t)count * elemsize);
                    }
                }
            }
            failed[b] = inner->forward(part, results[b], opt_band);
        }
        for (int b = 0; b < bands; b++) {
            if (failed[b] != 0) return failed[b];
            if (results[b].empty()) return -100;
        }

        const ncnn::Mat& head = results[0];
        const size_t out_elemsize = head.elemsize;
        top_blob.create(outw, outh, head.c, out_elemsize, head.elempack, opt.blob_allocator);
        if (top_blob.empty()) return -100;
        for (int b = 0; b < bands; b++) {
            const int from = (int)((long)length * b / bands);
            const int to = (int)((long)length * (b + 1) / bands);
            const ncnn::Mat& result = results[b];
            if (result.c != top_blob.c || result.elemsize != out_elemsize
                || (along_h ? (result.h != to - from || result.w != outw) : (result.w != to - from || result.h != outh))) {
                return -1;
            }
            for (int q = 0; q < top_blob.c; q++) {
                const ncnn::Mat src = result.channel(q);
                ncnn::Mat dst = top_blob.channel(q);
                if (along_h) {
                    memcpy((unsigned char*)dst.data + (size_t)from * outw * out_elemsize, src.data,
                           (size_t)(to - from) * outw * out_elemsize);
                } else {
                    for (int y = 0; y < outh; y++) {
                        memcpy((unsigned char*)dst.data + ((size_t)y * outw + from) * out_elemsize,
                               (const unsigned char*)src.data + (size_t)y * (to - from) * out_elemsize,
                               (size_t)(to - from) * out_elemsize);
                    }
                }
            }
        }
        return 0;
    }

    static ncnn::Layer* create(void* /*userdata*/) { return new BandConvolution; }

    static void destroy(ncnn::Layer* layer, void* /*userdata*/) { delete layer; }

private:
    // With more output channels NCNN has several groups to distribute.
    static const int kMaxOutputChannels = 8;
    // Below this many multiplications a layer takes less than a millisecond.
    static const long long kMinWork = 2000000;
    // Rows (or columns) of output a band has at least.
    static const int kMinBandLength = 8;

    // What the network asks a layer before it hands it a blob: the answers of NCNN's convolution.
    void takeOverFlags() {
        one_blob_only = inner->one_blob_only;
        support_inplace = inner->support_inplace;
        support_packing = inner->support_packing;
        support_bf16_storage = inner->support_bf16_storage;
        support_fp16_storage = inner->support_fp16_storage;
        support_int8_storage = inner->support_int8_storage;
        support_tensor_storage = inner->support_tensor_storage;
        support_any_packing = inner->support_any_packing;
        support_vulkan_packing = inner->support_vulkan_packing;
        support_vulkan_any_packing = inner->support_vulkan_any_packing;
    }

    ncnn::Layer* const inner;
    bool banded = false;
    int num_output = 0;
    int num_input = 0;
    int kernel_w = 0;
    int kernel_h = 0;
    int dilation_w = 1;
    int dilation_h = 1;
    int stride_w = 1;
    int stride_h = 1;
    int pad_left = 0;
    int pad_right = 0;
    int pad_top = 0;
    int pad_bottom = 0;
    float pad_value = 0.f;
};

} // namespace bluesharp

#endif // _OPENMP

#endif // BLUESHARP_BAND_CONVOLUTION_H
