package com.coderpage.mine.app.tally.module.backup;

import android.content.Context;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.coderpage.base.cache.Cache;
import com.coderpage.base.common.Callback;
import com.coderpage.base.common.IError;
import com.coderpage.base.common.NonThrowError;
import com.coderpage.mine.app.tally.common.error.ErrorCode;
import com.coderpage.mine.app.tally.persistence.model.Record;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.coderpage.base.utils.LogUtils.LOGE;
import static com.coderpage.base.utils.LogUtils.LOGI;
import static com.coderpage.base.utils.LogUtils.makeLogTag;

/**
 * @author abner-l. 2017-06-01
 * @since 0.4.0
 */

class BackupCache {

    private static final String TAG = makeLogTag(BackupCache.class);
    private static final String BACKUP_FOLDER_NAME = "backup";
    private static final String BACKUP_FILE_NAME = "backup";

    private static String DATA_ROOT_PATH = null;

    private Context mContext;
    private File backupFolder; // 备份文件夹
    private String backupFolderPath = DATA_ROOT_PATH + File.separator + BACKUP_FOLDER_NAME;
    // 使用下划线与短横线替代冒号和空格，兼容 Android 10+/11+ FUSE 及 FAT32/exFAT 文件系统
    private SimpleDateFormat backupFileDateFormat =
            new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault());
    private String mLastCreateError = "";

    BackupCache(Context context) {
        mContext = context;
        DATA_ROOT_PATH = context.getCacheDir().getPath();
        initBackupFolder();
    }

    private synchronized boolean initBackupFolder() {
        if (backupFolder != null && backupFolder.exists() && backupFolder.canWrite()) {
            return true;
        }

        // 优先使用原有外部存储目录，确保与历史备份路径一致
        File legacyFolder = getLegacyBackupFolder();
        if (ensureDirWritable(legacyFolder)) {
            backupFolder = legacyFolder;
            backupFolderPath = legacyFolder.getPath();
            return true;
        }

        // 兼容 Android 10+/11+ 分区存储：自动回退到应用专属外部存储目录（无需额外存储权限）
        File appExternalFolder = getAppExternalBackupFolder();
        if (ensureDirWritable(appExternalFolder)) {
            backupFolder = appExternalFolder;
            backupFolderPath = appExternalFolder.getPath();
            return true;
        }

        // 最终兜底：应用内部 files/backup 目录
        File internalFolder = getInternalBackupFolder();
        if (ensureDirWritable(internalFolder)) {
            backupFolder = internalFolder;
            backupFolderPath = internalFolder.getPath();
            return true;
        }

        LOGE(TAG, "create backup cache folder failed");
        return false;
    }

    private File getLegacyBackupFolder() {
        File cacheRoot = Cache.getCacheFolder(mContext);
        if (cacheRoot == null) {
            return null;
        }
        return new File(cacheRoot.getPath() + File.separator + BACKUP_FOLDER_NAME);
    }

    private File getAppExternalBackupFolder() {
        File extFiles = mContext.getExternalFilesDir(BACKUP_FOLDER_NAME);
        return extFiles;
    }

    private File getInternalBackupFolder() {
        return new File(mContext.getFilesDir(), BACKUP_FOLDER_NAME);
    }

    private boolean ensureDirWritable(File dir) {
        if (dir == null) {
            return false;
        }
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir.exists() && dir.isDirectory() && dir.canWrite();
    }

    /**
     * 依次在主备份目录、应用专属外部目录、应用内部目录尝试创建目标文件
     */
    private File createBackupFileWithFallback(String fileName) {
        mLastCreateError = "";
        List<File> candidateDirs = new ArrayList<>();
        if (backupFolder != null) {
            candidateDirs.add(backupFolder);
        }
        File legacy = getLegacyBackupFolder();
        if (legacy != null && !candidateDirs.contains(legacy)) {
            candidateDirs.add(legacy);
        }
        File appExternal = getAppExternalBackupFolder();
        if (appExternal != null && !candidateDirs.contains(appExternal)) {
            candidateDirs.add(appExternal);
        }
        File internal = getInternalBackupFolder();
        if (internal != null && !candidateDirs.contains(internal)) {
            candidateDirs.add(internal);
        }

        for (File dir : candidateDirs) {
            if (!ensureDirWritable(dir)) {
                continue;
            }
            File target = new File(dir, fileName);
            if (createFileIfNotExists(target)) {
                backupFolder = dir;
                backupFolderPath = dir.getPath();
                return target;
            }
        }
        return null;
    }

    /**
     * 备份消费记录到 JSON 文件中
     *
     * @param backupModel 备份数据对象
     * @param callback    备份结果回调
     *
     * @return 备份文件，如果备份成功返回文件对象，否则返回 null
     */
    File backup2JsonFile(BackupModel backupModel, Callback<Void, IError> callback) {
        String fileName = formatBackupJsonFileName();
        File file = createBackupFileWithFallback(fileName);
        if (file == null) {
            String errMsg = mLastCreateError.isEmpty()
                    ? "create backup file failed"
                    : "create backup file failed: " + mLastCreateError;
            callback.failure(new NonThrowError(ErrorCode.ILLEGAL_ARGS, errMsg));
            return null;
        }

        try (Writer fileWriter = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), "UTF-8"))) {
            JSON.writeJSONStringTo(
                    backupModel,
                    fileWriter,
                    SerializerFeature.WriteNullListAsEmpty,
                    SerializerFeature.WriteNullStringAsEmpty,
                    SerializerFeature.WriteNullNumberAsZero);
            fileWriter.flush();
            LOGI(TAG, "备份 JSON 文件成功 " + file.getAbsolutePath());
            callback.success(null);
        } catch (IOException e) {
            LOGE(TAG, "文件写入错误:", e);
            callback.failure(new NonThrowError(ErrorCode.UNKNOWN, "文件写入错误:" + e.getMessage()));
            return null;
        }

        return file;
    }

    private String formatBackupJsonFileName() {
        Calendar calendar = Calendar.getInstance();
        String dateFormatted = backupFileDateFormat.format(calendar.getTime());
        return BACKUP_FILE_NAME + "_" + dateFormatted + ".json";
    }

    File backup2CsvFile(BackupModel backupModel, Callback<Void, IError> callback) {
        String fileName = formatBackupCsvFileName();
        File file = createBackupFileWithFallback(fileName);
        if (file == null) {
            String errMsg = mLastCreateError.isEmpty()
                    ? "create backup file failed"
                    : "create backup file failed: " + mLastCreateError;
            callback.failure(new NonThrowError(ErrorCode.ILLEGAL_ARGS, errMsg));
            return null;
        }

        try (Writer fileWriter = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), "UTF-8"))) {
            // 写入 UTF-8 BOM，避免 Windows Excel 直接打开 CSV 时中文乱码
            fileWriter.write('\uFEFF');
            fileWriter.append("UUID,金额,分类,类型,日期,时间戳（毫秒）,备注\n");
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
            
            if (backupModel.getExpenseList() != null) {
                for (BackupModelRecord record : backupModel.getExpenseList()) {
                    String uuid = record.getSyncId() != null ? record.getSyncId() : "";
                    String amount = String.format(Locale.US, "%.2f", record.getAmount());
                    String category = record.getCategory() != null ? record.getCategory() : "";
                    String type = record.getType() == Record.TYPE_EXPENSE ? "支出" : "收入";
                    String date = record.getTime() > 0 ? sdf.format(new java.util.Date(record.getTime())) : "";
                    String timestamp = String.valueOf(record.getTime());
                    String desc = record.getDesc() != null ? record.getDesc() : "";
                    
                    uuid = escapeCsv(uuid);
                    category = escapeCsv(category);
                    desc = escapeCsv(desc);
                    
                    fileWriter.append(uuid).append(",")
                              .append(amount).append(",")
                              .append(category).append(",")
                              .append(type).append(",")
                              .append(date).append(",")
                              .append(timestamp).append(",")
                              .append(desc).append("\n");
                }
            }
            
            fileWriter.flush();
            LOGI(TAG, "备份 CSV 文件成功 " + file.getAbsolutePath());
            callback.success(null);
        } catch (IOException e) {
            LOGE(TAG, "文件写入错误:", e);
            callback.failure(new NonThrowError(ErrorCode.UNKNOWN, "文件写入错误:" + e.getMessage()));
            return null;
        }

        return file;
    }

    private String formatBackupCsvFileName() {
        Calendar calendar = Calendar.getInstance();
        String dateFormatted = backupFileDateFormat.format(calendar.getTime());
        return BACKUP_FILE_NAME + "_" + dateFormatted + ".csv";
    }
    
    private String escapeCsv(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private boolean createFileIfNotExists(File file) {
        if (file == null) {
            return false;
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        boolean createFileOk = true;
        if (!file.exists()) {
            try {
                createFileOk = file.createNewFile();
            } catch (IOException e) {
                createFileOk = false;
                mLastCreateError = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                LOGE(TAG, "创建文件失败:" + mLastCreateError);
            }
        }
        return createFileOk;
    }

    /**
     * 删除所有备份文件
     */
    public boolean deleteAllBackupFile() {
        for (File file : listBackupFiles()) {
            if (file != null && file.exists()) {
                file.delete();
            }
        }
        return true;
    }

    List<File> listBackupFiles() {
        List<File> result = new ArrayList<>();
        Set<String> seenPaths = new LinkedHashSet<>();

        List<File> folders = new ArrayList<>();
        File legacy = getLegacyBackupFolder();
        if (legacy != null) {
            folders.add(legacy);
        }
        File appExternal = getAppExternalBackupFolder();
        if (appExternal != null) {
            folders.add(appExternal);
        }
        File internal = getInternalBackupFolder();
        if (internal != null) {
            folders.add(internal);
        }

        for (File folder : folders) {
            if (folder == null || !folder.exists() || !folder.isDirectory()) {
                continue;
            }
            File[] files = folder.listFiles();
            if (files == null) {
                continue;
            }
            for (File f : files) {
                if (f != null && f.isFile() && seenPaths.add(f.getAbsolutePath())) {
                    result.add(f);
                }
            }
        }
        return result;
    }
}
