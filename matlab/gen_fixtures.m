% gen_fixtures.m -- generate MATLAB golden-reference vectors for DSP Lab.
%
% Every fixture embeds its own config block (MATLAB version, exact function
% call, parameters, date) so that a result found months later is reproducible.
% Filenames encode full scope so a debug run cannot silently overwrite a real
% result set. See DEVELOPMENT.md sections 3.1 and 3.3.
%
% Run via the MATLAB MCP tool `run_matlab_file`.

outDir = fullfile('D:','DSP_Android_App_development_Project','DspLab', ...
                  'app','src','test','resources','fixtures');
if ~exist(outDir,'dir')
    mkdir(outDir);
end

stamp = char(string(datetime('now','Format','yyyy-MM-dd')));
mlver = version();

fprintf('MATLAB %s\n', mlver);
fprintf('Writing fixtures to %s\n\n', outDir);

% ---------------------------------------------------------------------------
% Case 1: two-tone real signal, both tones exactly on bins (no leakage).
%   500 Hz -> bin 4, 1500 Hz -> bin 12, at fs=8000 with N=64.
% ---------------------------------------------------------------------------
N = 64; fs = 8000;
n = (0:N-1)';
x = 1.0*cos(2*pi*500*n/fs) + 0.5*cos(2*pi*1500*n/fs);
emit(outDir, sprintf('dft_twotone_N-%d_fs-%d_v1_%s.json', N, fs, stamp), ...
     x, fft(x), ...
     'fft(x)', ...
     sprintf('real two-tone: cos(2*pi*500*n/fs) + 0.5*cos(2*pi*1500*n/fs), N=%d, fs=%d', N, fs), ...
     N, fs, mlver, stamp);

% ---------------------------------------------------------------------------
% Case 2: real chirp. Broadband -- energy in every bin, so a bug confined to
% one part of the spectrum cannot hide.
% ---------------------------------------------------------------------------
N = 128; fs = 8000;
n = (0:N-1)';
t = n/fs;
x = chirp(t, 200, t(end), 3000);
x = x(:);
emit(outDir, sprintf('dft_chirp_N-%d_fs-%d_v1_%s.json', N, fs, stamp), ...
     x, fft(x), ...
     'fft(chirp(t,200,t(end),3000))', ...
     sprintf('real linear chirp 200->3000 Hz, N=%d, fs=%d', N, fs), ...
     N, fs, mlver, stamp);

% ---------------------------------------------------------------------------
% Case 3: COMPLEX exponential -- the sign-convention discriminator.
%   x[n] = exp(+j*2*pi*k0*n/N)  =>  X[k] = N*delta[k-k0]
% Under a flipped exponent sign the peak lands at N-k0 instead of k0, so this
% case fails loudly if the convention is wrong. It also exercises the complex
% input path, which the real-valued cases never touch.
% ---------------------------------------------------------------------------
N = 32; fs = 8000; k0 = 5;
n = (0:N-1)';
x = exp(1j*2*pi*k0*n/N);
emit(outDir, sprintf('dft_complexexp_N-%d_k0-%d_fs-%d_v1_%s.json', N, k0, fs, stamp), ...
     x, fft(x), ...
     sprintf('fft(exp(1j*2*pi*%d*n/%d))', k0, N), ...
     sprintf('complex exponential at bin k0=%d, N=%d, fs=%d -- expect X[k0]=N, else 0', k0, N, fs), ...
     N, fs, mlver, stamp);

% ---------------------------------------------------------------------------
% Case 4: off-bin tone -- deliberate spectral leakage. 1000.5 Hz at fs=8000,
% N=64 lands between bins 8 and 9, so every bin is non-zero. Verifies the
% transform on a signal with no exact analytic answer.
% ---------------------------------------------------------------------------
N = 64; fs = 8000; f0 = 1000.5;
n = (0:N-1)';
x = cos(2*pi*f0*n/fs);
emit(outDir, sprintf('dft_offbin_N-%d_fs-%d_v1_%s.json', N, fs, stamp), ...
     x, fft(x), ...
     'fft(cos(2*pi*1000.5*n/fs))', ...
     sprintf('off-bin tone %.1f Hz (between bins) -- leakage case, N=%d, fs=%d', f0, N, fs), ...
     N, fs, mlver, stamp);

% ---------------------------------------------------------------------------
% Case 5: large power-of-two, real. Exercises the radix-2 FFT at a size where
% the naive O(N^2) DFT would be slow, and where FFT error (log2(N) stages)
% should be *smaller* than naive DFT error (N summed terms).
% ---------------------------------------------------------------------------
N = 1024; fs = 8000;
n = (0:N-1)';
x = cos(2*pi*440*n/fs) + 0.4*cos(2*pi*1750*n/fs) + 0.15*cos(2*pi*3100*n/fs);
emit(outDir, sprintf('fft_radix2_N-%d_fs-%d_sig-3tone_v1_%s.json', N, fs, stamp), ...
     x, fft(x), ...
     'fft(three-tone real signal)', ...
     sprintf('real 3-tone 440/1750/3100 Hz, N=%d, fs=%d -- large radix-2 case', N, fs), ...
     N, fs, mlver, stamp);

% ---------------------------------------------------------------------------
% Case 6: power-of-two complex chirp. Complex input at radix-2 length, so the
% FFT's complex path is checked against MATLAB rather than only against our
% own naive DFT.
% ---------------------------------------------------------------------------
N = 256; fs = 8000;
n = (0:N-1)';
x = exp(1j*2*pi*(50*(n/fs) + 0.5*4000*(n/fs).^2));
emit(outDir, sprintf('fft_radix2_N-%d_fs-%d_sig-complexchirp_v1_%s.json', N, fs, stamp), ...
     x, fft(x), ...
     'fft(exp(1j*2*pi*(50*t + 0.5*4000*t.^2)))', ...
     sprintf('complex quadratic-phase chirp, N=%d, fs=%d', N, fs), ...
     N, fs, mlver, stamp);

% ---------------------------------------------------------------------------
% Window functions. BOTH conventions emitted for every window, because the
% whole point is that symmetric (divisor N-1) and periodic (divisor N) differ.
% Odd length 33 included: an odd-length symmetric window has an exact 1.0 at
% its centre sample, which even lengths never have.
% ---------------------------------------------------------------------------
winTypes = {'rectangular','hann','hamming','blackman'};
for wi = 1:numel(winTypes)
    wname = winTypes{wi};
    for N = [33 64]
        for symIdx = 1:2
            if symIdx == 1
                symName = 'symmetric';
            else
                symName = 'periodic';
            end

            switch wname
                case 'rectangular'
                    w = ones(N,1);
                    callStr = sprintf('ones(%d,1)', N);
                case 'hann'
                    if symIdx == 1
                        w = hann(N);            callStr = sprintf('hann(%d)', N);
                    else
                        w = hann(N,'periodic'); callStr = sprintf('hann(%d,''periodic'')', N);
                    end
                case 'hamming'
                    if symIdx == 1
                        w = hamming(N);            callStr = sprintf('hamming(%d)', N);
                    else
                        w = hamming(N,'periodic'); callStr = sprintf('hamming(%d,''periodic'')', N);
                    end
                case 'blackman'
                    if symIdx == 1
                        w = blackman(N);            callStr = sprintf('blackman(%d)', N);
                    else
                        w = blackman(N,'periodic'); callStr = sprintf('blackman(%d,''periodic'')', N);
                    end
            end

            emitVector(outDir, ...
                sprintf('win_%s_N-%d_sym-%s_v1_%s.json', wname, N, symName, stamp), ...
                w, callStr, ...
                sprintf('%s window, N=%d, %s convention (divisor %s)', ...
                        wname, N, symName, ternary(symIdx==1,'N-1','N')), ...
                N, symName, mlver, stamp);
        end
    end
end

% ---------------------------------------------------------------------------
% FIR designs via fir1. Cutoffs are NYQUIST-normalised (1.0 == fs/2).
% Both scaled (default) and 'noscale' are emitted: the default normalises gain
% to 1 at the type's natural reference point, and a design that matched only
% the unscaled form would be silently wrong by a constant factor.
% Highpass and bandstop use EVEN orders only -- odd order gives an even-length
% symmetric filter, which has a forced zero at Nyquist and cannot pass it.
% ---------------------------------------------------------------------------
firCases = { ...
    struct('name','lowpass',  'order',20, 'wn',0.3,        'mode','',     'win','hamming'), ...
    struct('name','lowpass',  'order',40, 'wn',0.6,        'mode','',     'win','hamming'), ...
    struct('name','lowpass',  'order',21, 'wn',0.25,       'mode','',     'win','hamming'), ...
    struct('name','highpass', 'order',20, 'wn',0.4,        'mode','high', 'win','hamming'), ...
    struct('name','bandpass', 'order',30, 'wn',[0.3 0.6],  'mode','',     'win','hamming'), ...
    struct('name','bandstop', 'order',30, 'wn',[0.3 0.6],  'mode','stop', 'win','hamming'), ...
    struct('name','lowpass',  'order',20, 'wn',0.3,        'mode','',     'win','hann'), ...
    struct('name','lowpass',  'order',20, 'wn',0.3,        'mode','',     'win','blackman'), ...
    struct('name','lowpass',  'order',20, 'wn',0.3,        'mode','',     'win','rectangular') ...
};

for ci = 1:numel(firCases)
    c = firCases{ci};
    L = c.order + 1;
    switch c.win
        case 'hamming',     wv = hamming(L);
        case 'hann',        wv = hann(L);
        case 'blackman',    wv = blackman(L);
        case 'rectangular', wv = ones(L,1);
    end

    for scIdx = 1:2
        if scIdx == 1
            scName = 'scaled';
            if isempty(c.mode)
                b = fir1(c.order, c.wn, wv);
                callStr = sprintf('fir1(%d,%s,%s(%d))', c.order, mat2str(c.wn), c.win, L);
            else
                b = fir1(c.order, c.wn, c.mode, wv);
                callStr = sprintf('fir1(%d,%s,''%s'',%s(%d))', c.order, mat2str(c.wn), c.mode, c.win, L);
            end
        else
            scName = 'noscale';
            if isempty(c.mode)
                b = fir1(c.order, c.wn, wv, 'noscale');
                callStr = sprintf('fir1(%d,%s,%s(%d),''noscale'')', c.order, mat2str(c.wn), c.win, L);
            else
                b = fir1(c.order, c.wn, c.mode, wv, 'noscale');
                callStr = sprintf('fir1(%d,%s,''%s'',%s(%d),''noscale'')', c.order, mat2str(c.wn), c.mode, c.win, L);
            end
        end

        if numel(c.wn) == 1
            wnTag = sprintf('wn-%g', c.wn);
        else
            wnTag = sprintf('wn-%g-%g', c.wn(1), c.wn(2));
        end

        emitVector(outDir, ...
            sprintf('fir_%s_ord-%d_%s_win-%s_%s_v1_%s.json', ...
                    c.name, c.order, wnTag, c.win, scName, stamp), ...
            b, callStr, ...
            sprintf('fir1 %s, order %d, cutoff %s (Nyquist-normalised), %s window, %s', ...
                    c.name, c.order, mat2str(c.wn), c.win, scName), ...
            L, scName, mlver, stamp);
    end
end

% ---------------------------------------------------------------------------
% IIR: Butterworth via bilinear (butter) and via impulse invariance (impinvar).
% Cutoffs for butter are NYQUIST-normalised and denote the -3 dB point.
% impinvar takes an ANALOG prototype plus a sample rate and does no prewarping.
% ---------------------------------------------------------------------------
iirCases = { ...
    struct('kind','bilinear_lp', 'order',2, 'wn',0.1,  'fs',0), ...
    struct('kind','bilinear_lp', 'order',4, 'wn',0.3,  'fs',0), ...
    struct('kind','bilinear_lp', 'order',6, 'wn',0.5,  'fs',0), ...
    struct('kind','bilinear_lp', 'order',8, 'wn',0.7,  'fs',0), ...
    struct('kind','bilinear_hp', 'order',2, 'wn',0.3,  'fs',0), ...
    struct('kind','bilinear_hp', 'order',4, 'wn',0.3,  'fs',0), ...
    struct('kind','impinvar_lp', 'order',1, 'wn',1.0,  'fs',10), ...
    struct('kind','impinvar_lp', 'order',2, 'wn',1.0,  'fs',8), ...
    struct('kind','impinvar_lp', 'order',3, 'wn',2.0,  'fs',20), ...
    struct('kind','impinvar_lp', 'order',4, 'wn',1.0,  'fs',8) ...
};

for ii = 1:numel(iirCases)
    c = iirCases{ii};
    switch c.kind
        case 'bilinear_lp'
            [bq,aq] = butter(c.order, c.wn);
            callStr = sprintf('butter(%d,%g)', c.order, c.wn);
            descStr = sprintf('Butterworth lowpass order %d, Wn=%g (Nyquist-normalised, -3dB), bilinear with prewarp', c.order, c.wn);
            fname = sprintf('iir_butter_lp_ord-%d_wn-%g_v1_%s.json', c.order, c.wn, stamp);
        case 'bilinear_hp'
            [bq,aq] = butter(c.order, c.wn, 'high');
            callStr = sprintf('butter(%d,%g,''high'')', c.order, c.wn);
            descStr = sprintf('Butterworth highpass order %d, Wn=%g', c.order, c.wn);
            fname = sprintf('iir_butter_hp_ord-%d_wn-%g_v1_%s.json', c.order, c.wn, stamp);
        case 'impinvar_lp'
            [zp,pp,kp] = buttap(c.order);
            % scale the normalised prototype to analog cutoff c.wn rad/s
            [bs,as] = zp2tf(zp, pp*c.wn, kp*c.wn^c.order);
            [bq,aq] = impinvar(bs, as, c.fs);
            callStr = sprintf('impinvar(zp2tf(buttap(%d) scaled to %g rad/s), fs=%g)', c.order, c.wn, c.fs);
            descStr = sprintf('Butterworth lowpass order %d by impulse invariance, analog cutoff %g rad/s, fs=%g, T-scaled convention', c.order, c.wn, c.fs);
            fname = sprintf('iir_impinvar_lp_ord-%d_wc-%g_fs-%g_v1_%s.json', c.order, c.wn, c.fs, stamp);
    end
    emitFilter(outDir, fname, bq, aq, callStr, descStr, c.order, mlver, stamp);
end

fprintf('\nDone.\n');


% =========================================================================
function emitFilter(outDir, fname, b, a, callStr, descStr, order, mlver, stamp)
    s = struct();
    s.config = struct( ...
        'generator',      'matlab/gen_fixtures.m', ...
        'matlab_version', mlver, ...
        'function_call',  callStr, ...
        'description',    descStr, ...
        'order',          order, ...
        'date',           stamp);
    s.b = b(:)';
    s.a = a(:)';

    full = fullfile(outDir, fname);
    fid = fopen(full, 'w');
    if fid < 0
        error('cannot open %s for writing', full);
    end
    fwrite(fid, jsonencode(s, 'PrettyPrint', true));
    fclose(fid);
    fprintf('  wrote %s\n', fname);
end

function out = ternary(cond, a, b)
    if cond
        out = a;
    else
        out = b;
    end
end

function emitVector(outDir, fname, w, callStr, descStr, N, symName, mlver, stamp)
    s = struct();
    s.config = struct( ...
        'generator',      'matlab/gen_fixtures.m', ...
        'matlab_version', mlver, ...
        'function_call',  callStr, ...
        'description',    descStr, ...
        'symmetry',       symName, ...
        'N',              N, ...
        'date',           stamp);
    s.values = w(:)';

    full = fullfile(outDir, fname);
    fid = fopen(full, 'w');
    if fid < 0
        error('cannot open %s for writing', full);
    end
    fwrite(fid, jsonencode(s, 'PrettyPrint', true));
    fclose(fid);
    fprintf('  wrote %s\n', fname);
end

function emit(outDir, fname, x, X, callStr, descStr, N, fs, mlver, stamp)
    s = struct();
    s.config = struct( ...
        'generator',      'matlab/gen_fixtures.m', ...
        'matlab_version', mlver, ...
        'function_call',  callStr, ...
        'description',    descStr, ...
        'convention',     ['MATLAB/Proakis: forward X[k]=sum x[n]exp(-j2*pi*k*n/N) ' ...
                           'with NO scaling; inverse carries 1/N'], ...
        'N',              N, ...
        'fs_hz',          fs, ...
        'date',           stamp);
    s.input_real  = real(x(:))';
    s.input_imag  = imag(x(:))';
    s.output_real = real(X(:))';
    s.output_imag = imag(X(:))';

    full = fullfile(outDir, fname);
    fid = fopen(full, 'w');
    if fid < 0
        error('cannot open %s for writing', full);
    end
    fwrite(fid, jsonencode(s, 'PrettyPrint', true));
    fclose(fid);
    fprintf('  wrote %s  (N=%d)\n', fname, N);
end
